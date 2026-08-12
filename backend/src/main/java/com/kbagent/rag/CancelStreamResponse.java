package com.kbagent.rag;

public record CancelStreamResponse(String assistantMessageId, String status, boolean cancelled) {
}
