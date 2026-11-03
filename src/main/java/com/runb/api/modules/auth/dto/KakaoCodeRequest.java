package com.runb.api.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 카카오 인가 코드 → 로그인 표 (POST /api/auth/oauth/kakao/code)
 * @param redirectUri 인가 코드를 받을 때 쓴 주소. 카카오가 그때 값과 같은지 확인하므로 서버가 따로 검사하지 않는다
 */
public record KakaoCodeRequest(
        @NotBlank(message = "카카오 로그인 정보가 필요합니다.")
        String code,

        @NotBlank(message = "카카오 로그인 정보가 필요합니다.")
        @Size(max = 2048, message = "카카오 로그인 정보가 올바르지 않습니다.")
        String redirectUri
) {

    // 인가 코드가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "KakaoCodeRequest[code=***, redirectUri=" + redirectUri + "]";
    }
}
