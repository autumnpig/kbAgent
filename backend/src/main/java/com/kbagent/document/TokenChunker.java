package com.kbagent.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class TokenChunker {

    private final int chunkTokens;
    private final int overlapTokens;

    public TokenChunker(
            @Value("${kbagent.document.chunk-tokens}") int chunkTokens,
            @Value("${kbagent.document.chunk-overlap-tokens}") int overlapTokens
    ) {
        if (chunkTokens < 10 || overlapTokens < 0 || overlapTokens >= chunkTokens) {
            throw new IllegalArgumentException("切块参数不合法：overlap 必须小于 chunk tokens");
        }
        this.chunkTokens = chunkTokens;
        this.overlapTokens = overlapTokens;
    }

    public List<DocumentChunk> chunk(String documentId, int processingVersion, ParsedDocument document) {
        List<DocumentChunk> chunks = new ArrayList<>();
        for (ParsedPage page : document.pages()) {
            appendPageChunks(documentId, processingVersion, page, chunks);
        }
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("文档没有可入库的正文内容");
        }
        return List.copyOf(chunks);
    }

    public int estimateTokens(String value) {
        int tokens = 0;
        int latinRun = 0;
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint)) {
                if (latinRun > 0) {
                    tokens += Math.max(1, (latinRun + 3) / 4);
                    latinRun = 0;
                }
            } else if (isCjk(codePoint)) {
                if (latinRun > 0) {
                    tokens += Math.max(1, (latinRun + 3) / 4);
                    latinRun = 0;
                }
                tokens++;
            } else if (Character.isLetterOrDigit(codePoint)) {
                latinRun++;
            } else {
                if (latinRun > 0) {
                    tokens += Math.max(1, (latinRun + 3) / 4);
                    latinRun = 0;
                }
                tokens++;
            }
        }
        if (latinRun > 0) {
            tokens += Math.max(1, (latinRun + 3) / 4);
        }
        return tokens;
    }

    private void appendPageChunks(
            String documentId,
            int processingVersion,
            ParsedPage page,
            List<DocumentChunk> output
    ) {
        String text = page.text();
        if (text == null || text.isBlank()) {
            return;
        }
        int start = 0;
        while (start < text.length()) {
            int end = maximumEnd(text, start, chunkTokens);
            end = preferBoundary(text, start, end);
            String content = text.substring(start, end).trim();
            if (!content.isEmpty()) {
                output.add(new DocumentChunk(
                        UUID.randomUUID().toString(),
                        documentId,
                        processingVersion,
                        output.size(),
                        page.pageNumber(),
                        content,
                        estimateTokens(content)
                ));
            }
            if (end >= text.length()) {
                break;
            }
            int nextStart = overlapTokens == 0 ? end : startForOverlap(text, start, end);
            start = Math.max(start + 1, nextStart);
            while (start < text.length() && Character.isWhitespace(text.charAt(start))) {
                start++;
            }
        }
    }

    private int maximumEnd(String text, int start, int tokenLimit) {
        int low = Math.min(text.length(), start + 1);
        int high = text.length();
        int best = low;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            middle = safeBoundary(text, middle);
            int tokens = estimateTokens(text.substring(start, middle));
            if (tokens <= tokenLimit) {
                best = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return Math.max(start + 1, safeBoundary(text, best));
    }

    private int preferBoundary(String text, int start, int end) {
        if (end >= text.length()) {
            return end;
        }
        int minimum = start + Math.max(1, (end - start) * 4 / 5);
        for (int index = end - 1; index >= minimum; index--) {
            char current = text.charAt(index);
            if (current == '\n' || current == '。' || current == '！' || current == '？' || current == ';' || current == '；') {
                return index + 1;
            }
        }
        return end;
    }

    private int startForOverlap(String text, int lowerBound, int end) {
        int low = lowerBound;
        int high = end;
        int best = end;
        while (low <= high) {
            int middle = safeBoundary(text, (low + high) >>> 1);
            int tokens = estimateTokens(text.substring(middle, end));
            if (tokens <= overlapTokens) {
                best = middle;
                high = middle - 1;
            } else {
                low = middle + 1;
            }
        }
        return best;
    }

    private int safeBoundary(String value, int index) {
        if (index > 0 && index < value.length()
                && Character.isLowSurrogate(value.charAt(index))
                && Character.isHighSurrogate(value.charAt(index - 1))) {
            return index - 1;
        }
        return index;
    }

    private boolean isCjk(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || script == Character.UnicodeScript.HANGUL;
    }
}
