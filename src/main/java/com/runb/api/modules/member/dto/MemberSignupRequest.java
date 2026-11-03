package com.runb.api.modules.member.dto;

import com.runb.api.modules.terms.entity.TermsType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 회원가입 요청 (POST /api/members)
 * 프론트 runp-web 의 회원가입 화면이 보내는 값과 같다.
 */
public record MemberSignupRequest(
        @NotBlank(message = "아이디를 입력해 주세요.")
        @Pattern(regexp = "^[a-z0-9]{4,20}$", message = "아이디는 영문 소문자와 숫자로 4~20자여야 합니다.")
        String loginId,

        // 규칙은 PasswordRule 참고 (비밀번호 변경과 같은 규칙)
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Pattern(regexp = PasswordRule.REGEXP, message = PasswordRule.MESSAGE)
        String password,

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 255, message = "이메일은 255자 이하여야 합니다.")
        String email,

        // 이 이메일로 인증번호를 확인하고 받은 토큰 (POST /api/auth/signup-email/verify). 30분 동안 쓸 수 있다.
        // 이메일 인증을 꺼 두었으면(signup.email-verification-enabled=false) 보내지 않아도 된다. 확인은 SignupEmailService.checkVerified
        String emailVerificationToken,

        // 010-1234-5678 / 01012345678 모두 허용, 저장할 때는 숫자만 남긴다.
        @NotBlank(message = "휴대폰 번호를 입력해 주세요.")
        @Pattern(regexp = "^01[016789]-?\\d{4}-?\\d{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone,

        // 동의한 약관 유형 (예: ["SERVICE", "PRIVACY_COLLECTION"])
        @NotNull(message = "약관 동의 정보가 필요합니다.")
        List<@NotNull TermsType> agreedTerms
) {

    // 비밀번호·이메일 인증 토큰이 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "MemberSignupRequest[loginId=" + loginId + ", email=" + email + ", agreedTerms=" + agreedTerms + "]";
    }
}
