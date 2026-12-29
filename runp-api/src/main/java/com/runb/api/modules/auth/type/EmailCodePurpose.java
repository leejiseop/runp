package com.runb.api.modules.auth.type;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 이메일 인증번호를 어디에 쓰는지
 * 용도마다 인증번호를 따로 저장한다 → 아이디 찾기로 받은 인증번호로 비밀번호를 바꿀 수 없다.
 */
@Getter
@RequiredArgsConstructor
public enum EmailCodePurpose {

    FIND_LOGIN_ID("find-login-id", "아이디 찾기"),
    RESET_PASSWORD("reset-password", "비밀번호 찾기"),
    SIGNUP("signup", "회원가입"); // 메일 제목: "[런팟] 회원가입 인증번호"

    private final String key;   // Redis 키에 들어가는 이름
    private final String title; // 메일 제목·본문에 들어가는 이름
}
