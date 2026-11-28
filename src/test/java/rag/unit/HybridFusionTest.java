package rag.unit;

import rag.retrieval.RetrievedChunk;
import rag.retrieval.TestAccess;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HybridFusionTest {

    private static RetrievedChunk chunk(String name, double similarity) {
        return new RetrievedChunk(UUID.nameUUIDFromBytes(name.getBytes()), UUID.randomUUID(), name, 0, name, similarity, 0);
    }

    @Test
    void chunkFoundByBothRetrieversOutranksChunksFoundByOne() {
        RetrievedChunk a = chunk("a", 0.80), b = chunk("b", 0.70), c = chunk("c", 0.0);
        List<RetrievedChunk> fused = TestAccess.fuse(List.of(a, b), List.of(c, b), 3);

        assertThat(fused).extracting(RetrievedChunk::title).first().isEqualTo("b");
        assertThat(fused).hasSize(3);
    }

    @Test
    void keepsSemanticSimilarityForGuardrailAndZeroForKeywordOnlyHits() {
        RetrievedChunk a = chunk("a", 0.65), k = chunk("k", 0.0);
        List<RetrievedChunk> fused = TestAccess.fuse(List.of(a), List.of(k), 5);

        assertThat(fused).filteredOn(r -> r.title().equals("a")).first()
                .extracting(RetrievedChunk::similarity).isEqualTo(0.65);
        assertThat(fused).filteredOn(r -> r.title().equals("k")).first()
                .extracting(RetrievedChunk::similarity).isEqualTo(0.0);
    }

    @Test
    void respectsTopK() {
        List<RetrievedChunk> many = List.of(chunk("1", .9), chunk("2", .8), chunk("3", .7), chunk("4", .6));
        assertThat(TestAccess.fuse(many, List.of(), 2)).extracting(RetrievedChunk::title).containsExactly("1", "2");
    }
}
