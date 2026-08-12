package com.kbagent.rag;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AskQuestionRequest(
        @NotBlank(message = "不能为空")
        @Size(max = 4000, message = "不能超过 4000 个字符")
        String question,
        @Size(max = 100, message = "不能超过 100 个字符") String clientRequestId
) {
}
