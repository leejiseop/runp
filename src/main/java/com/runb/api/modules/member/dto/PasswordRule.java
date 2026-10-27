package com.runb.api.modules.member.dto;

/**
 * 비밀번호 규칙 (회원가입·비밀번호 변경 공통)
 * 프론트 runp-web 의 constants/user.js PASSWORD_RULE 과 같은 값이다. 바꿀 때는 양쪽을 같이 바꾼다.
 *
 * 영문·숫자·특수문자를 각각 1자 이상 포함한 8~64자 (공백·한글 불가)
 * BCrypt 는 72바이트까지만 해시하므로 ASCII 로 제한해 길이를 보장한다.
 */
public final class PasswordRule {

    public static final String REGEXP = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]{8,64}$";

    public static final String MESSAGE = "비밀번호는 영문, 숫자, 특수문자를 모두 포함해 8~64자여야 합니다.";

    private PasswordRule() {
    }
}
