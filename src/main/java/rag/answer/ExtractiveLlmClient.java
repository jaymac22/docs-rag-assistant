package rag.answer;

import rag.retrieval.RetrievedChunk;

import java.util.List;

/**
 * No-LLM mode: answers with the most relevant passages verbatim, each cited.
 * Useful for demos without a model server, and as a deterministic stand-in for tests.
 */
public class ExtractiveLlmClient implements LlmClient {

    @Override
    public String complete(Prompt prompt) {
        List<RetrievedChunk> context = prompt.context();
        StringBuilder answer = new StringBuilder("Most relevant passages:\n");
        for (int i = 0; i < Math.min(2, context.size()); i++) {
            answer.append("\n- ").append(firstSentences(context.get(i).content(), 2))
                    .append(" [").append(i + 1).append(']');
        }
        return answer.toString();
    }

    @Override
    public String modelName() {
        return "extractive";
    }

    static String firstSentences(String text, int n) {
        String[] sentences = text.replaceAll("\\s+", " ").strip().split("(?<=[.!?])\\s+");
        return String.join(" ", java.util.Arrays.copyOf(sentences, Math.min(n, sentences.length)));
    }
}
