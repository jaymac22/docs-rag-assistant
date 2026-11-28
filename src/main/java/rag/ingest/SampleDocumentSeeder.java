package rag.ingest;

import rag.retrieval.ChunkRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Loads the bundled sample corpus on startup when rag.seed-samples=true. */
@Component
@ConditionalOnProperty(name = "rag.seed-samples", havingValue = "true")
public class SampleDocumentSeeder implements ApplicationRunner {

    private final IngestionService ingestion;
    private final ChunkRepository chunks;

    public SampleDocumentSeeder(IngestionService ingestion, ChunkRepository chunks) {
        this.ingestion = ingestion;
        this.chunks = chunks;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        for (Resource doc : new PathMatchingResourcePatternResolver().getResources("classpath:sample-docs/*.md")) {
            String name = doc.getFilename();
            if (!chunks.existsByTitle(IngestionService.titleFrom(name))) {
                ingestion.ingest(name, doc.getContentAsByteArray());
            }
        }
    }
}
