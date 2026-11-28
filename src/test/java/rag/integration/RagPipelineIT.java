package rag.integration;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import rag.retrieval.HybridRetriever;
import rag.retrieval.RetrievedChunk;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end over real pgvector with the real embedding model, and the extractive answerer
 * so the result is deterministic. Includes a small retrieval evaluation that fails the build
 * if retrieval quality regresses.
 */
@SpringBootTest(properties = {"rag.llm.provider=extractive", "rag.seed-samples=true"})
@AutoConfigureMockMvc
class RagPipelineIT {

    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static {
        PG.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PG::getJdbcUrl);
        registry.add("spring.datasource.username", PG::getUsername);
        registry.add("spring.datasource.password", PG::getPassword);
    }

    record GoldenQuestion(String question, String expectedTitle, String expectedPhrase) {
    }

    @Autowired
    HybridRetriever retriever;
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    @Test
    void retrievalQualityMeetsTheBar() throws IOException {
        List<GoldenQuestion> golden = json.readValue(new ClassPathResource("eval/golden.json").getInputStream(),
                new TypeReference<>() {
                });

        int docHits = 0, passageHits = 0;
        double reciprocalRankSum = 0;
        for (GoldenQuestion q : golden) {
            List<RetrievedChunk> top = retriever.retrieve(q.question(), 5);
            boolean docHit = top.stream().limit(3).anyMatch(c -> c.title().equals(q.expectedTitle()));
            int rank = -1;
            for (int i = 0; i < top.size(); i++) {
                if (top.get(i).content().toLowerCase(Locale.ROOT).contains(q.expectedPhrase().toLowerCase(Locale.ROOT))) {
                    rank = i + 1;
                    break;
                }
            }
            if (docHit) docHits++;
            if (rank > 0) {
                passageHits++;
                reciprocalRankSum += 1.0 / rank;
            }
            System.out.printf("  %-4s %-80s -> rank %s%n", rank > 0 ? "OK" : "MISS", q.question(),
                    rank > 0 ? rank : "-");
        }

        double docHitRate = (double) docHits / golden.size();
        double passageRecall = (double) passageHits / golden.size();
        double mrr = reciprocalRankSum / golden.size();
        System.out.printf("%nRetrieval eval (%d questions): doc hit@3=%.2f  passage recall@5=%.2f  MRR=%.2f%n%n",
                golden.size(), docHitRate, passageRecall, mrr);

        assertThat(docHitRate).as("document hit rate @3").isGreaterThanOrEqualTo(0.85);
        assertThat(passageRecall).as("passage recall @5").isGreaterThanOrEqualTo(0.75);
    }

    @Test
    void askReturnsAGroundedAnswerWithCitations() throws Exception {
        mvc.perform(post("/api/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How far will roadside assistance tow my car?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(true))
                .andExpect(jsonPath("$.model").value("extractive"))
                .andExpect(jsonPath("$.citations[0].title").value("roadside-and-glass-faq"));
    }

    @Test
    void offTopicQuestionsAreRefusedWithoutCallingTheModel() throws Exception {
        mvc.perform(post("/api/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is a good recipe for sourdough bread?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grounded").value(false))
                .andExpect(jsonPath("$.citations").isEmpty())
                .andExpect(jsonPath("$.generationMs").value(0));
    }

    @Test
    void uploadsAreChunkedAndUnsupportedTypesRejected() throws Exception {
        MockMultipartFile txt = new MockMultipartFile("file", "office-hours.txt", "text/plain",
                "Claims office hours are 8am to 8pm Central, Monday through Saturday.".getBytes());
        mvc.perform(multipart("/api/documents").file(txt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("office-hours"))
                .andExpect(jsonPath("$.chunkCount").value(1));

        MockMultipartFile exe = new MockMultipartFile("file", "virus.exe", "application/octet-stream", new byte[]{1, 2});
        mvc.perform(multipart("/api/documents").file(exe)).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void blankQuestionsAreRejected() throws Exception {
        mvc.perform(post("/api/ask").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }
}
