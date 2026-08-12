package com.kbagent.rag;

public record QuestionAnswer(
        ChatMessage userMessage,
        ChatMessage assistantMessage,
        boolean refused
) {
}
