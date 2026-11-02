package com.runb.api.modules.auth.oauth;

/**
 * 소셜 로그인에서 제공사마다 다른 부분: 프론트가 보낸 토큰을 검증해서 사용자 정보를 꺼낸다.
 * 구현체를 @Component 로 등록하면 OAuthVerifierRegistry 가 provider() 로 찾아 쓴다.
 * 회원 찾기·연동·가입·토큰 발급은 OAuthLoginService 가 제공사와 상관없이 처리한다.
 *
 * 제공사를 붙일 때 참고:
 * - 애플: ID 토큰이라 구글과 같은 방식(JWKS)으로 검증한다. 이메일은 처음 로그인 때만 주고 숨김 릴레이 주소일 수 있다.
 *   탈퇴 때 애플 토큰 철회(revoke) API 를 불러야 해서, 그때 탈퇴 처리용 메서드를 이 인터페이스에 추가한다.
 * - 인가 코드 방식인 제공사는 카카오처럼 한다: 서버가 코드로 사용자를 확인해 표(ticket)를 발급하고, 그 표를 token 으로 받는다
 *   (KakaoOAuthService, KakaoOAuthVerifier, OAuthTicketRepository).
 */
public interface OAuthVerifier {

    OAuthProvider provider();

    /** 설정(client id 등)이 있어야 true. false 면 이 제공사 로그인은 400 */
    boolean isEnabled();

    /**
     * @param token 프론트가 제공사에서 받은 토큰 (구글은 ID 토큰)
     * @throws com.runb.api.exception.UnauthorizedException 위조·만료됐거나 우리 앱용으로 발급된 토큰이 아님
     * @throws com.runb.api.exception.BadGatewayException   제공사 서버(공개키 등)에 연결하지 못함
     */
    OAuthUserInfo verify(String token);
}
