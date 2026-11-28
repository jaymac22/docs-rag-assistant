package rag.unit;

import rag.answer.AnswerService;
import rag.answer.LlmClient;
import rag.config.RagProperties;
import rag.retrieval.HybridRetriever;
import rag.retrieval.RetrievedChunk;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnswerServiceTest {

    private final RagProperties props = new RagProperties(600, 100, 5, 0.30, false,
            new RagProperties.Llm("extractive", 0.1, null, null));
    private final HybridRetriever retriever = mock(HybridRetriever.class);
    private final AtomicInteger llmCalls = new AtomicInteger();

    private AnswerService service(String llmReply) {
        LlmClient llm = prompt -> {
            llmCalls.incrementAndGet();
            assertThat(prompt.user()).contains("[1]").contains("Question:");
            return llmReply;
        };
        return new AnswerService(retriever, llm, props, new SimpleMeterRegistry());
    }

    private static RetrievedChunk chunk(String title, String text, double similarity) {
        return new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), title, 0, text, similarity, 0.03);
    }

    @Test
    void returnsOnlyTheSourcesTheModelCited() {
        when(retriever.retrieve(anyString(), anyInt())).thenReturn(List.of(
                chunk("policy", "Towing is covered up to 15 miles.", 0.71),
                chunk("faq", "Lockout service is free.", 0.52)));

        AnswerService.Answer answer = service("Up to 15 miles [1].").ask("How far is towing?", null);

        assertThat(answer.grounded()).isTrue();
        assertThat(answer.citations()).singleElement()
                .satisfies(c -> {
                    assertThat(c.number()).isEqualTo(1);
                    assertThat(c.title()).isEqualTo("policy");
                });
    }

    @Test
    void skipsTheModelWhenNothingRelevantWasRetrieved() {
        when(retriever.retrieve(anyString(), anyInt())).thenReturn(List.of(chunk("policy", "Unrelated.", 0.12)));

        AnswerService.Answer answer = service("should not be called").ask("Best sourdough recipe?", null);

        assertThat(answer.answer()).isEqualTo(AnswerService.NOT_FOUND);
        assertThat(answer.grounded()).isFalse();
        assertThat(llmCalls).hasValue(0);
    }

    @Test
    void uncitedAnswersAreFlaggedAsUngrounded() {
        when(retriever.retrieve(anyString(), anyInt())).thenReturn(List.of(chunk("policy", "Text.", 0.6)));

        AnswerService.Answer answer = service("Probably yes.").ask("Is it covered?", null);

        assertThat(answer.grounded()).isFalse();
        assertThat(answer.citations()).isEmpty();
    }
}
