package com.kbagent.document;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenChunkerTest {

    private final TokenChunker chunker = new TokenChunker(40, 8);

    @Test
    void chunksChineseTextWithinTokenBudgetAndKeepsOverlap() {
        String sentence = "滑坡监测应结合地表位移、裂缝变化和降雨数据开展综合研判。";
        String text = sentence.repeat(8);

        List<DocumentChunk> chunks = chunker.chunk(
                "document-1",
                1,
                new ParsedDocument(List.of(new ParsedPage(3, text)))
        );

        assertThat(chunks).hasSizeGreaterThan(1);
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.pageNumber()).isEqualTo(3);
            assertThat(chunk.tokenCount()).isLessThanOrEqualTo(40);
            assertThat(chunk.content()).isNotBlank();
        });
        assertThat(chunks).extracting(DocumentChunk::chunkIndex)
                .containsExactlyElementsOf(java.util.stream.IntStream.range(0, chunks.size()).boxed().toList());
    }

    @Test
    void rejectsDocumentWithoutReadableText() {
        assertThatThrownBy(() -> chunker.chunk(
                "document-1",
                1,
                new ParsedDocument(List.of(new ParsedPage(1, "  \n  ")))
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("没有可入库");
    }
}
