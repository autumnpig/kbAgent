package com.kbagent.rag;

public interface ChatModelClient {

    ChatModelResult generate(String systemPrompt, String userPrompt);

    String model();

    default ChatStreamResult stream(String systemPrompt, String userPrompt, java.util.function.Consumer<String> tokenConsumer) {
        ChatModelResult result = generate(systemPrompt, userPrompt);
        tokenConsumer.accept(result.content());
        return new ChatStreamResult(result.content(), ChatUsage.estimated(systemPrompt + userPrompt, result.content(), 1));
    }
}
