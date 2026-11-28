package rag.answer;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;

/** Adapts any LangChain4j {@link ChatModel} (Ollama, OpenAI, Azure OpenAI, Bedrock, ...). */
public class LangChainLlmClient implements LlmClient {

    private final ChatModel model;
    private final String name;

    public LangChainLlmClient(ChatModel model, String name) {
        this.model = model;
        this.name = name;
    }

    @Override
    public String complete(Prompt prompt) {
        return model.chat(SystemMessage.from(prompt.system()), UserMessage.from(prompt.user()))
                .aiMessage()
                .text();
    }

    @Override
    public String modelName() {
        return name;
    }
}
