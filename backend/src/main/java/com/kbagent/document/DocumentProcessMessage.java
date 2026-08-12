package com.kbagent.document;

public record DocumentProcessMessage(String documentId, int processingVersion) {
}
