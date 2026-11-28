package rag.retrieval;

import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hybrid retrieval: semantic (pgvector) and lexical (Postgres FTS) result lists are merged with
 * <a href="https://plg.uwaterloo.ca/~gvcormac/cormacksigir09-rrf.pdf">Reciprocal Rank Fusion</a>.
 * RRF only uses ranks, so there is no need to normalise two incomparable score scales.
 */
@Component
public class HybridRetriever {

    /** Standard RRF damping constant from the original paper. */
    static final int RRF_K = 60;

    private final ChunkRepository chunks;
    private final EmbeddingModel embeddings;

    public HybridRetriever(ChunkRepository chunks, EmbeddingModel embeddings) {
        this.chunks = chunks;
        this.embeddings = embeddings;
    }

    public List<RetrievedChunk> retrieve(String question, int topK) {
        float[] query = embeddings.embed(question).content().vector();
        int candidates = Math.max(topK * 4, 20);
        List<RetrievedChunk> semantic = chunks.vectorSearch(query, candidates);
        List<RetrievedChunk> lexical = chunks.keywordSearch(question, candidates);
        return fuse(semantic, lexical, topK);
    }

    static List<RetrievedChunk> fuse(List<RetrievedChunk> semantic, List<RetrievedChunk> lexical, int topK) {
        Map<UUID, RetrievedChunk> byId = new LinkedHashMap<>();
        Map<UUID, Double> scores = new LinkedHashMap<>();
        Map<UUID, Double> similarity = new LinkedHashMap<>();

        for (int rank = 0; rank < semantic.size(); rank++) {
            RetrievedChunk c = semantic.get(rank);
            byId.putIfAbsent(c.chunkId(), c);
            scores.merge(c.chunkId(), 1.0 / (RRF_K + rank + 1), Double::sum);
            similarity.put(c.chunkId(), c.similarity());
        }
        for (int rank = 0; rank < lexical.size(); rank++) {
            RetrievedChunk c = lexical.get(rank);
            byId.putIfAbsent(c.chunkId(), c);
            scores.merge(c.chunkId(), 1.0 / (RRF_K + rank + 1), Double::sum);
        }

        return byId.values().stream()
                .map(c -> c.withScore(scores.get(c.chunkId()), similarity.getOrDefault(c.chunkId(), 0.0)))
                .sorted(Comparator.comparingDouble(RetrievedChunk::score).reversed())
                .limit(topK)
                .toList();
    }
}
