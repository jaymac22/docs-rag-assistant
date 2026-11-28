package rag.ingest;

import rag.config.RagProperties;
import rag.retrieval.ChunkRepository;
import rag.retrieval.ChunkRepository.DocumentRow;
import rag.retrieval.ChunkRepository.NewChunk;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** extract → redact PII → split → embed (batched) → store, in one transaction. */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final TextExtractor extractor;
    private final EmbeddingModel embeddings;
    private final ChunkRepository chunks;
    private final DocumentSplitter splitter;

    public IngestionService(TextExtractor extractor, EmbeddingModel embeddings, ChunkRepository chunks,
                            RagProperties props) {
        this.extractor = extractor;
        this.embeddings = embeddings;
        this.chunks = chunks;
        // Recursive splitting keeps paragraphs, then sentences, together where possible.
        this.splitter = DocumentSplitters.recursive(props.chunkSize(), props.chunkOverlap());
    }

    @Transactional
    public DocumentRow ingest(String filename, byte[] bytes) {
        TextExtractor.Extracted extracted = extractor.extract(filename, bytes);
        String text = PiiRedactor.redact(extracted.text()).strip();
        if (text.isEmpty()) {
            throw new TextExtractor.UnsupportedDocumentException("No extractable text in " + filename);
        }

        List<TextSegment> segments = splitter.split(Document.from(text));
        List<Embedding> vectors = embeddings.embedAll(segments).content();

        UUID documentId = UUID.randomUUID();
        List<NewChunk> rows = new ArrayList<>(segments.size());
        for (int i = 0; i < segments.size(); i++) {
            rows.add(new NewChunk(UUID.randomUUID(), i, segments.get(i).text(), vectors.get(i).vector()));
        }

        DocumentRow doc = new DocumentRow(documentId, titleFrom(filename), extracted.contentType(),
                text.length(), rows.size(), Instant.now());
        chunks.insertDocument(doc);
        chunks.insertChunks(documentId, rows);
        log.info("Ingested '{}' as {} chunks", doc.title(), rows.size());
        return doc;
    }

    static String titleFrom(String filename) {
        String base = filename == null ? "untitled" : filename.replaceAll(".*[/\\\\]", "");
        int dot = base.lastIndexOf('.');
        return dot > 0 ? base.substring(0, dot) : base;
    }
}
