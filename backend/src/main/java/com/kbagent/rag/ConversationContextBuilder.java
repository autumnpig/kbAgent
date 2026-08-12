package com.kbagent.rag;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ConversationContextBuilder {
    private final int tokenBudget;

    public ConversationContextBuilder(@Value("${kbagent.rag.context-token-budget:6000}") int tokenBudget) {
        this.tokenBudget = tokenBudget;
    }

    public String build(List<ChatMessage> messages) {
        List<String> completeTurns = new ArrayList<>();
        for (int i = 0; i + 1 < messages.size(); i++) {
            ChatMessage user = messages.get(i);
            ChatMessage assistant = messages.get(i + 1);
            if (user.role() == ChatRole.USER && assistant.role() == ChatRole.ASSISTANT
                    && user.status() == MessageStatus.COMPLETED && assistant.status() == MessageStatus.COMPLETED) {
                completeTurns.add("用户：" + user.content() + "\n助手：" + assistant.content());
                i++;
            }
        }
        List<String> selected = new ArrayList<>();
        int used = 0;
        for (int i = completeTurns.size() - 1; i >= 0; i--) {
            String turn = completeTurns.get(i);
            int tokens = ChatUsage.estimated(turn, "", 0).promptTokens();
            if (used + tokens > tokenBudget) break;
            selected.addFirst(turn);
            used += tokens;
        }
        return String.join("\n\n", selected);
    }
}
