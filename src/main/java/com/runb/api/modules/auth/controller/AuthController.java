package com.runb.api.modules.auth.controller;

import com.runb.api.global.security.RefreshTokenCookie;
import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.KakaoCodeRequest;
import com.runb.api.modules.auth.dto.LoginRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.OAuthLoginRequest;
import com.runb.api.modules.auth.dto.OAuthTicketResponse;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.modules.auth.service.GuestLoginService;
import com.runb.api.modules.auth.service.KakaoOAuthService;
import com.runb.api.modules.auth.service.OAuthLoginService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 · 토큰 재발급 · 로그아웃 API
 * - access token 은 응답 본문으로 준다. 프론트는 메모리에만 두고 Authorization: Bearer {accessToken} 헤더로 보낸다.
 * - refresh token 은 HttpOnly 쿠키(refresh_token, Path=/api/auth)로 준다. 프론트 JS 는 값을 읽지 않고,
 *   브라우저가 재발급·로그아웃 요청에 알아서 실어 보낸다 (다른 도메인이면 프론트가 withCredentials 를 켠다).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final OAuthLoginService oAuthLoginService;
    private final KakaoOAuthService kakaoOAuthService;
    private final GuestLoginService guestLoginService;
    private final RefreshTokenCookie refreshTokenCookie;

    /**
     * 로그인 (인증 불필요)
     * 요청: POST /api/auth/login (본문: { "loginId": "...", "password": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": LoginResponse } + Set-Cookie: refresh_token
     * 실패: HTTP 401 (아이디가 없거나 비밀번호가 틀림)
     */
    @PostMapping("/login")
    public ResponseEntity<DataResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        return withRefreshTokenCookie(authService.login(request));
    }

    /**
     * 소셜 로그인·가입 (인증 불필요). provider: google, kakao (이후 apple 을 같은 주소로 추가)
     * 요청: POST /api/auth/oauth/google (본문: { "token": "구글 ID 토큰", "agreedTerms": ["SERVICE", ...] })
     *   - 카카오의 token 은 아래 POST /api/auth/oauth/kakao/code 로 받은 표(ticket)다.
     *   - 처음에는 token 만 보낸다. agreedTerms 는 404 를 받은 뒤 가입할 때만 보낸다.
     * 응답: 아이디 로그인과 같다. HTTP 200 + { "code": 200, "message": "OK", "data": LoginResponse } + Set-Cookie: refresh_token
     * 실패:
     *   - 404: 가입되지 않은 계정 → 프론트는 약관 동의를 받고 같은 token 에 agreedTerms 를 담아 다시 보낸다
     *   - 400: 지원하지 않는 제공사, 이메일 인증을 하지 않은 계정, 필수 약관 미동의
     *   - 401: 토큰이 위조·만료됐거나 우리 앱용 토큰이 아님 (프론트는 access token 재발급을 시도하지 않는다)
     *   - 409: 같은 소셜 계정으로 동시에 처음 로그인함
     *   - 502: 제공사 서버(공개키)에 연결하지 못함
     */
    @PostMapping("/oauth/{provider}")
    public ResponseEntity<DataResponse<LoginResponse>> oauthLogin(
            @PathVariable String provider,
            @Valid @RequestBody OAuthLoginRequest request
    ) {
        return withRefreshTokenCookie(oAuthLoginService.login(provider, request));
    }

    /**
     * 카카오 인가 코드 → 로그인 표 (인증 불필요). 받은 token 으로 위의 소셜 로그인(POST /api/auth/oauth/kakao)을 호출한다.
     * 요청: POST /api/auth/oauth/kakao/code (본문: { "code": "인가 코드", "redirectUri": "인가 코드를 받은 주소" })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "token": "...", "expiresIn": 600 } }
     * 실패:
     *   - 400: 카카오 로그인 설정이 없음, 형식 오류
     *   - 401: 인가 코드가 만료됐거나 이미 썼거나 주소가 맞지 않음 → 다시 로그인한다
     *   - 502: 카카오 서버에 연결하지 못했거나 서버 설정(시크릿 등)이 틀림
     */
    @PostMapping("/oauth/kakao/code")
    public DataResponse<OAuthTicketResponse> issueKakaoTicket(@Valid @RequestBody KakaoCodeRequest request) {
        return DataResponse.of(kakaoOAuthService.issueTicket(request));
    }

    /**
     * 게스트로 로그인 (인증 불필요, 시연용) — 부를 때마다 임의의 계정을 새로 만들고 로그인시킨다.
     * 요청: POST /api/auth/guest (본문 없음)
     * 응답: 아이디 로그인과 같다. HTTP 200 + { "code": 200, "message": "OK", "data": LoginResponse } + Set-Cookie: refresh_token
     */
    @PostMapping("/guest")
    public ResponseEntity<DataResponse<LoginResponse>> guestLogin() {
        return withRefreshTokenCookie(guestLoginService.login());
    }

    /**
     * access token 재발급 (인증 불필요, refresh token 쿠키로 확인)
     * 요청: POST /api/auth/refresh (본문 없음, 쿠키: refresh_token)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": TokenResponse } + Set-Cookie: 새 refresh_token
     * 실패: HTTP 401 (쿠키 없음, 만료·위조·이미 쓴 토큰, 로그아웃한 경우) → 프론트는 다시 로그인시킨다
     */
    @PostMapping("/refresh")
    public ResponseEntity<DataResponse<TokenResponse>> refresh(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken
    ) {
        return withRefreshTokenCookie(authService.refresh(refreshToken));
    }

    /**
     * 로그아웃 (access token 필요)
     * 요청: POST /api/auth/logout (헤더: Authorization: Bearer {accessToken})
     * 응답: HTTP 204, 본문 없음 + refresh_token 쿠키 삭제
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Long memberId) {
        authService.logout(memberId);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.expire().toString())
                .build();
    }

    private <T> ResponseEntity<DataResponse<T>> withRefreshTokenCookie(AuthResult<T> result) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.create(result.refreshToken()).toString())
                .body(DataResponse.of(result.body()));
    }
}
