package com.runb.api.modules.auth.dto;

import com.runb.api.modules.terms.entity.TermsType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 소셜 로그인·가입 요청 (POST /api/auth/oauth/{provider})
 * 처음에는 token 만 보낸다. 가입되지 않은 계정이면 404 → 프론트가 약관 동의를 받고 같은 token 에 agreedTerms 를 담아 다시 보낸다.
 */
public record OAuthLoginRequest(
        // 프론트가 제공사에서 받은 토큰 (구글은 ID 토큰)
        @NotBlank(message = "로그인 정보가 필요합니다.")
        String token,

        // 동의한 약관 유형 (예: ["SERVICE", "PRIVACY_COLLECTION"]). 가입할 때만 보낸다. 이미 가입한 회원이면 무시한다.
        List<@NotNull TermsType> agreedTerms
) {

    // 토큰이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "OAuthLoginRequest[agreedTerms=" + agreedTerms + "]";
    }
}
