package com.runb.api.modules.terms.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 약관 동의(POST /api/users/me/consents) 요청 양식
 * 중복 ID, 존재 여부, 최신 개정본인지는 Service 에서 검사한다.
 */
public record ConsentCreateRequest(

        @NotEmpty(message = "동의할 약관을 1개 이상 선택해야 합니다.")
        List<@NotNull(message = "개정본 ID 는 null 일 수 없습니다.") Long> termsRevisionIds
) {
}
