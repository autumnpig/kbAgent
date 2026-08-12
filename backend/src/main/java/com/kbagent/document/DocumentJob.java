package com.kbagent.document;

public record DocumentJob(long id, String documentId, int processingVersion, int attempts) {
}
