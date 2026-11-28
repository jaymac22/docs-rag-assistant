package rag.web;

import rag.answer.AnswerService;
import rag.ingest.IngestionService;
import rag.retrieval.ChunkRepository;
import rag.retrieval.ChunkRepository.DocumentRow;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class RagController {

    public record AskRequest(@NotBlank @Size(max = 1000) String question,
                             @Min(1) @Max(10) Integer topK) {
    }

    private final IngestionService ingestion;
    private final AnswerService answers;
    private final ChunkRepository chunks;

    public RagController(IngestionService ingestion, AnswerService answers, ChunkRepository chunks) {
        this.ingestion = ingestion;
        this.answers = answers;
        this.chunks = chunks;
    }

    @PostMapping(path = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a .pdf, .md or .txt document to the knowledge base")
    public ResponseEntity<DocumentRow> upload(@RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ingestion.ingest(file.getOriginalFilename(), file.getBytes()));
    }

    @GetMapping("/documents")
    public List<DocumentRow> documents() {
        return chunks.listDocuments();
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        return chunks.deleteDocument(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @PostMapping("/ask")
    @Operation(summary = "Ask a question; the answer cites the passages it used")
    public AnswerService.Answer ask(@Valid @RequestBody AskRequest request) {
        return answers.ask(request.question(), request.topK());
    }
}
