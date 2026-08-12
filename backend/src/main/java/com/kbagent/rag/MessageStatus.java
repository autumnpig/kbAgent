package com.kbagent.rag;

public enum MessageStatus {
    PENDING,
    RETRIEVING,
    GENERATING,
    COMPLETED,
    FAILED,
    CANCELLED
}
