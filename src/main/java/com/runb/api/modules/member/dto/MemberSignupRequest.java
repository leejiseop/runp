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

        // 영문·숫자·특수문자를 각각 1자 이상 포함한 8~64자 (공백·한글 불가)
        // BCrypt 는 72바이트까지만 해시하므로 ASCII 로 제한해 길이를 보장한다.
        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Pattern(
                regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]{8,64}$",
                message = "비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~64자여야 합니다."
        )
        String password,

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 255, message = "이메일은 255자 이하여야 합니다.")
        String email,

        // 010-1234-5678 / 01012345678 모두 허용, 저장할 때는 숫자만 남긴다.
        @NotBlank(message = "휴대폰 번호를 입력해 주세요.")
        @Pattern(regexp = "^01[016789]-?\\d{3,4}-?\\d{4}$", message = "휴대폰 번호 형식이 올바르지 않습니다.")
        String phone,

        // 동의한 약관 유형 (예: ["SERVICE", "PRIVACY_COLLECTION"])
        @NotNull(message = "약관 동의 정보가 필요합니다.")
        List<@NotNull TermsType> agreedTerms
) {

    // 비밀번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "MemberSignupRequest[loginId=" + loginId + ", email=" + email + ", agreedTerms=" + agreedTerms + "]";
    }
}
