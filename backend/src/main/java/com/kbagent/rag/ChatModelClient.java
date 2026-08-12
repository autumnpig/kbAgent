package com.kbagent.rag;

public interface ChatModelClient {

    ChatModelResult generate(String systemPrompt, String userPrompt);

    String model();
}
