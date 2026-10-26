package com.runb.api.modules.crew.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrewCommentRequest(
        @NotBlank(message = "댓글 내용을 입력해 주세요.")
        @Size(max = 100, message = "댓글은 100자 이하로 입력해 주세요.")
        String content
) {
}