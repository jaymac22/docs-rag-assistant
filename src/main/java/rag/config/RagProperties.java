package rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        int chunkSize,
        int chunkOverlap,
        int topK,
        double minSimilarity,
        boolean seedSamples,
        Llm llm) {

    public record Llm(String provider, double temperature, Ollama ollama, OpenAi openai) {
    }

    public record Ollama(String baseUrl, String model) {
    }

    public record OpenAi(String apiKey, String model) {
    }
}
