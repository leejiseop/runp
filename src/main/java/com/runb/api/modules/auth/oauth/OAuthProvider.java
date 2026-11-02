package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.BadRequestException;

import java.util.Arrays;
import java.util.Locale;

/**
 * 소셜 로그인 제공사. member_social_account.provider 에 이름 그대로 저장한다.
 * 제공사를 추가할 때: 여기에 값 추가 → OAuthVerifier 구현체(@Component) 추가 → application.yml 의 oauth.{제공사} 설정 추가.
 */
public enum OAuthProvider {
    GOOGLE,
    KAKAO;

    // 경로 값(POST /api/auth/oauth/{provider})은 소문자로 받는다 (예: google)
    public static OAuthProvider from(String value) {
        return Arrays.stream(values())
                .filter(provider -> provider.name().equals(value.toUpperCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("지원하지 않는 로그인 방식입니다."));
    }

    // 소셜 가입 회원의 자동 아이디 앞부분 (예: google_3f9a0c1b7e2d)
    public String loginIdPrefix() {
        return name().toLowerCase(Locale.ROOT);
    }
}
