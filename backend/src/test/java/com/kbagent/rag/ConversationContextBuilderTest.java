package com.kbagent.rag;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationContextBuilderTest {
    @Test
    void keepsRecentCompleteTurnsAndNeverIncludesHalfOrFailedTurns() {
        ConversationContextBuilder builder = new ConversationContextBuilder(30);
        List<ChatMessage> messages = List.of(
                message("u1", ChatRole.USER, "很早的问题", MessageStatus.COMPLETED),
                message("a1", ChatRole.ASSISTANT, "很早的回答", MessageStatus.COMPLETED),
                message("u2", ChatRole.USER, "最近问题", MessageStatus.COMPLETED),
                message("a2", ChatRole.ASSISTANT, "最近回答", MessageStatus.COMPLETED),
                message("u3", ChatRole.USER, "失败问题", MessageStatus.COMPLETED),
                message("a3", ChatRole.ASSISTANT, "失败回答", MessageStatus.FAILED)
        );

        String context = builder.build(messages);

        assertThat(context).contains("最近问题", "最近回答").doesNotContain("失败问题", "失败回答");
    }

    @Test
    void refusesToSplitAnOversizedTurn() {
        ConversationContextBuilder builder = new ConversationContextBuilder(1);
        assertThat(builder.build(List.of(
                message("u", ChatRole.USER, "一个很长的问题", MessageStatus.COMPLETED),
                message("a", ChatRole.ASSISTANT, "一个很长的回答", MessageStatus.COMPLETED)
        ))).isEmpty();
    }

    private ChatMessage message(String id, ChatRole role, String content, MessageStatus status) {
        return new ChatMessage(id, "session", role, content, status, false, null, Instant.now(), List.of(), null);
    }
}
