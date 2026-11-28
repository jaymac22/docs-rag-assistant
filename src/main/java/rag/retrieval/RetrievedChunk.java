package rag.retrieval;

import java.util.UUID;

/**
 * A chunk returned by retrieval.
 *
 * @param similarity cosine similarity to the question (0 when the chunk was only found by keyword search)
 * @param score      fused Reciprocal Rank Fusion score used for final ordering
 */
public record RetrievedChunk(
        UUID chunkId,
        UUID documentId,
        String title,
        int chunkIndex,
        String content,
        double similarity,
        double score) {

    public RetrievedChunk withScore(double newScore, double newSimilarity) {
        return new RetrievedChunk(chunkId, documentId, title, chunkIndex, content, newSimilarity, newScore);
    }
}
