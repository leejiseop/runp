package com.runb.api.modules.auth.oauth;

/**
 * 제공사 토큰에서 꺼낸 사용자 정보. 제공사마다 다른 응답을 이 모양으로 맞춘다.
 * @param providerId    제공사의 사용자 고유 id (구글은 sub). 회원을 찾는 키
 * @param email         제공사가 알려 준 이메일. 없을 수 있다 (예: 카카오에서 이메일 동의를 받지 않음)
 * @param emailVerified 제공사가 이 이메일의 주인임을 확인했는지. false 면 같은 이메일 회원과 연동하지 않는다
 */
public record OAuthUserInfo(
        OAuthProvider provider,
        String providerId,
        String email,
        boolean emailVerified
) {
}
