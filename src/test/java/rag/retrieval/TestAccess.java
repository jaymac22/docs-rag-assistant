package rag.retrieval;

import java.util.List;

/** Exposes package-private retrieval helpers to tests in other packages. */
public final class TestAccess {

    private TestAccess() {
    }

    public static List<RetrievedChunk> fuse(List<RetrievedChunk> semantic, List<RetrievedChunk> lexical, int k) {
        return HybridRetriever.fuse(semantic, lexical, k);
    }

    public static String vectorLiteral(float[] v) {
        return ChunkRepository.toVectorLiteral(v);
    }
}
