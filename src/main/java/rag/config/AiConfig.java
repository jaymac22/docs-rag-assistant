package rag.config;

import rag.answer.ExtractiveLlmClient;
import rag.answer.LangChainLlmClient;
import rag.answer.LlmClient;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2.AllMiniLmL6V2EmbeddingModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class AiConfig {

    /** Runs in-process via ONNX Runtime: fast, free, and keeps document text on this machine. */
    @Bean
    EmbeddingModel embeddingModel() {
        return new AllMiniLmL6V2EmbeddingModel();
    }

    /** The answer model is swappable by config; the rest of the pipeline only sees {@link LlmClient}. */
    @Bean
    LlmClient llmClient(RagProperties props) {
        RagProperties.Llm llm = props.llm();
        return switch (llm.provider()) {
            case "ollama" -> {
                ChatModel model = OllamaChatModel.builder()
                        .baseUrl(llm.ollama().baseUrl())
                        .modelName(llm.ollama().model())
                        .temperature(llm.temperature())
                        .timeout(Duration.ofSeconds(120))
                        .build();
                yield new LangChainLlmClient(model, "ollama/" + llm.ollama().model());
            }
            case "openai" -> {
                if (llm.openai().apiKey() == null || llm.openai().apiKey().isBlank()) {
                    throw new IllegalStateException("rag.llm.provider=openai requires OPENAI_API_KEY");
                }
                ChatModel model = OpenAiChatModel.builder()
                        .apiKey(llm.openai().apiKey())
                        .modelName(llm.openai().model())
                        .temperature(llm.temperature())
                        .timeout(Duration.ofSeconds(60))
                        .build();
                yield new LangChainLlmClient(model, "openai/" + llm.openai().model());
            }
            case "extractive" -> new ExtractiveLlmClient();
            default -> throw new IllegalStateException("Unknown rag.llm.provider: " + llm.provider());
        };
    }
}
