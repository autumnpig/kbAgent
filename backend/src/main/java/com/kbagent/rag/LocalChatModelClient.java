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
}
