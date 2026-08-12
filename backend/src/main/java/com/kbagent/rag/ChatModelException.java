package com.kbagent.rag;

public class ChatModelException extends RuntimeException {
    public enum Reason { TIMEOUT, RATE_LIMIT, UNAVAILABLE, INVALID_RESPONSE }

    private final Reason reason;

    public ChatModelException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public ChatModelException(Reason reason, String message) {
        this(reason, message, null);
    }

    public Reason reason() {
        return reason;
    }
}
