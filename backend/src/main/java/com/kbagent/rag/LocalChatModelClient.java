package com.kbagent.rag;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "kbagent.chat.provider", havingValue = "local", matchIfMissing = true)
public class LocalChatModelClient implements ChatModelClient {

    @Override
    public ChatModelResult generate(String systemPrompt, String userPrompt) {
        int marker = userPrompt.indexOf("\n\n问题：");
        String evidence = marker < 0 ? userPrompt : userPrompt.substring(0, marker);
        return new ChatModelResult("根据知识库资料，" + evidence.replaceFirst("^参考资料：\\s*", "").strip());
    }

    @Override
    public String model() {
        return "local-deterministic";
    }

    @Override
    public ChatStreamResult stream(String systemPrompt, String userPrompt, java.util.function.Consumer<String> consumer) {
        String content = generate(systemPrompt, userPrompt).content();
        int[] points = content.codePoints().toArray();
        StringBuilder completed = new StringBuilder();
        for (int offset = 0; offset < points.length; offset += 8) {
            if (Thread.currentThread().isInterrupted()) throw new StreamCancelledException();
            String token = new String(points, offset, Math.min(8, points.length - offset));
            consumer.accept(token);
            completed.append(token);
        }
        return new ChatStreamResult(completed.toString(), ChatUsage.estimated(systemPrompt + userPrompt, content, 1));
    }
}
