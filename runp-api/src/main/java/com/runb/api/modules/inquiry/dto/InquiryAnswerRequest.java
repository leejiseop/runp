package com.runb.api.modules.inquiry.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 민원 답변(PUT /api/admin/inquiries/{inquiryId}/answer) 요청 양식
 */
public record InquiryAnswerRequest(

        @NotBlank(message = "답변 내용은 필수입니다.")
        @Size(max = 2000, message = "답변 내용은 2000자 이하여야 합니다.")
        String answer
) {
}
