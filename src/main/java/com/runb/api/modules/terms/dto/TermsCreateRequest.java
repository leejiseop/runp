package com.runb.api.modules.terms.dto;

import com.runb.api.global.validation.ValidEnum;
import com.runb.api.modules.terms.entity.TermsType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 약관 생성(POST /api/admin/terms) 요청 양식. 최초 개정본을 함께 만든다.
 * type 은 TermsType 상수 이름이어야 한다 (회원가입·동의 흐름이 종류별로 동작해서 임의 값은 받지 않는다).
 */
public record TermsCreateRequest(

        @NotBlank(message = "약관 종류는 필수입니다.")
        @ValidEnum(enumClass = TermsType.class, message = "정의되지 않은 약관 종류입니다.")
        String type,

        @NotBlank(message = "약관 제목은 필수입니다.")
        @Size(max = 100, message = "약관 제목은 100자 이하여야 합니다.")
        String title,

        @NotBlank(message = "약관 버전은 필수입니다.")
        @Size(max = 20, message = "약관 버전은 20자 이하여야 합니다.")
        String version,

        @NotBlank(message = "약관 본문은 필수입니다.")
        String content,

        @NotNull(message = "필수 약관 여부는 필수입니다.")
        Boolean mandatory
) {
}
