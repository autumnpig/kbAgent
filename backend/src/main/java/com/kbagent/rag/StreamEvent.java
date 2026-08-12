package com.kbagent.rag;

import java.util.List;

public record StreamEvent(
        String type,
        String requestId,
        String userMessageId,
        String assistantMessageId,
        String status,
        String delta,
        Boolean refused,
        List<Citation> citations,
        ChatMessage message,
        StreamMetrics metrics,
        String errorCode,
        String errorMessage
) {
    static StreamEvent start(String requestId, String user, String assistant) {
        return new StreamEvent("start", requestId, user, assistant, null, null, null, null, null, null, null, null);
    }
    static StreamEvent status(String requestId, String user, String assistant, String status) {
        return new StreamEvent("status", requestId, user, assistant, status, null, null, null, null, null, null, null);
    }
    static StreamEvent delta(String requestId, String user, String assistant, String delta) {
        return new StreamEvent("delta", requestId, user, assistant, null, delta, null, null, null, null, null, null);
    }
    static StreamEvent citations(String requestId, String user, String assistant, List<Citation> citations) {
        return new StreamEvent("citations", requestId, user, assistant, null, null, null, citations, null, null, null, null);
    }
    static StreamEvent done(String requestId, String user, String assistant, ChatMessage message, StreamMetrics metrics) {
        return new StreamEvent("done", requestId, user, assistant, null, null, message.refused(), message.citations(), message, metrics, null, null);
    }
    static StreamEvent terminal(String type, String requestId, String user, String assistant, String code, String message) {
        return new StreamEvent(type, requestId, user, assistant, null, null, null, List.of(), null, null, code, message);
    }
}
