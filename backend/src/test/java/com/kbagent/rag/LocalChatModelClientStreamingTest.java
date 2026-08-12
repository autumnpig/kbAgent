package com.kbagent.rag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalChatModelClientStreamingTest {
    @Test
    void emitsMultipleRealDeltasAndReturnsMatchingContentAndUsage() {
        LocalChatModelClient client = new LocalChatModelClient();
        List<String> deltas = new ArrayList<>();

        ChatStreamResult result = client.stream("规则", "参考资料：这里是足够长的测试资料，用于产生多个流式增量。\n\n问题：是什么？", deltas::add);

        assertThat(deltas).hasSizeGreaterThan(1);
        assertThat(String.join("", deltas)).isEqualTo(result.content());
        assertThat(result.usage().promptTokens()).isPositive();
        assertThat(result.usage().completionTokens()).isPositive();
    }

    @Test
    void observesCancellationBetweenDeltas() {
        LocalChatModelClient client = new LocalChatModelClient();
        assertThatThrownBy(() -> client.stream("规则", "参考资料：足够长的资料内容用于取消测试。\n\n问题：是什么？", token -> {
            Thread.currentThread().interrupt();
        })).isInstanceOf(StreamCancelledException.class);
        Thread.interrupted();
    }
}
