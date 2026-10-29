package com.runb.api.modules.terms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 약관 개정본 추가(POST /api/admin/terms/{termsId}/revisions) 요청 양식
 */
public record TermsRevisionCreateRequest(

        @NotBlank(message = "약관 버전은 필수입니다.")
        @Size(max = 20, message = "약관 버전은 20자 이하여야 합니다.")
        String version,

        @NotBlank(message = "약관 본문은 필수입니다.")
        String content,

        @NotNull(message = "필수 약관 여부는 필수입니다.")
        Boolean mandatory
) {
}
