package rag.answer;

import rag.retrieval.RetrievedChunk;

import java.util.List;

/** Minimal seam between the RAG pipeline and whichever model generates the answer. */
@FunctionalInterface
public interface LlmClient {

    record Prompt(String system, String user, List<RetrievedChunk> context) {
    }

    String complete(Prompt prompt);

    default String modelName() {
        return "custom";
    }
}
