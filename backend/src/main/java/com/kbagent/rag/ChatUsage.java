package com.kbagent.rag;

public record ChatUsage(int promptTokens, int completionTokens, int attempts) {
    public static ChatUsage estimated(String prompt, String completion, int attempts) {
        return new ChatUsage(estimate(prompt), estimate(completion), attempts);
    }

    private static int estimate(String value) {
        if (value == null || value.isEmpty()) return 0;
        long cjk = value.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN).count();
        return Math.max(1, (int) cjk + (value.length() - (int) cjk + 3) / 4);
    }
}
