package rag.answer;

import rag.config.RagProperties;
import rag.retrieval.HybridRetriever;
import rag.retrieval.RetrievedChunk;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class AnswerService {

    public static final String NOT_FOUND = "I couldn't find that in the documents.";

    public record Citation(int number, UUID documentId, String title, int chunkIndex,
                           String snippet, double similarity) {
    }

    public record Answer(String answer, boolean grounded, List<Citation> citations, String model,
                         long retrievalMs, long generationMs) {
    }

    private final HybridRetriever retriever;
    private final LlmClient llm;
    private final RagProperties props;
    private final MeterRegistry meters;

    public AnswerService(HybridRetriever retriever, LlmClient llm, RagProperties props, MeterRegistry meters) {
        this.retriever = retriever;
        this.llm = llm;
        this.props = props;
        this.meters = meters;
    }

    public Answer ask(String question, Integer topK) {
        int k = topK == null ? props.topK() : Math.min(Math.max(topK, 1), 10);

        long t0 = System.nanoTime();
        List<RetrievedChunk> context = retriever.retrieve(question, k);
        long retrievalMs = (System.nanoTime() - t0) / 1_000_000;

        double best = context.stream().mapToDouble(RetrievedChunk::similarity).max().orElse(0);
        if (best < props.minSimilarity()) {
            // Retrieval guardrail: nothing relevant enough, so skip the LLM entirely.
            meters.counter("rag.answers", "outcome", "no_context").increment();
            return new Answer(NOT_FOUND, false, List.of(), llm.modelName(), retrievalMs, 0);
        }

        long t1 = System.nanoTime();
        String text = Timer.builder("rag.generation").tag("model", llm.modelName()).register(meters)
                .record((Supplier<String>) () -> llm.complete(PromptBuilder.build(question, context)));
        long generationMs = (System.nanoTime() - t1) / 1_000_000;

        Set<Integer> cited = CitationParser.citedIndexes(text, context.size());
        boolean grounded = !cited.isEmpty() && !text.contains(NOT_FOUND);
        List<Citation> citations = cited.stream().map(i -> toCitation(i, context.get(i))).toList();

        meters.counter("rag.answers", "outcome", grounded ? "grounded" : "ungrounded").increment();
        return new Answer(text.strip(), grounded, citations, llm.modelName(), retrievalMs, generationMs);
    }

    private static Citation toCitation(int index, RetrievedChunk c) {
        String snippet = c.content().length() > 280 ? c.content().substring(0, 277).strip() + "..." : c.content();
        return new Citation(index + 1, c.documentId(), c.title(), c.chunkIndex(), snippet,
                Math.round(c.similarity() * 1000) / 1000.0);
    }
}
