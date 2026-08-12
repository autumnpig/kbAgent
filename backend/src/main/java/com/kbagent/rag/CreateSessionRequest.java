package com.kbagent.rag;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSessionRequest(
        @Size(max = 120, message = "不能超过 120 个字符") String title
) {
}
