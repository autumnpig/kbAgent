package com.kbagent.rag;

import java.util.List;

public record SessionDetail(ChatSession session, List<ChatMessage> messages) {
}
