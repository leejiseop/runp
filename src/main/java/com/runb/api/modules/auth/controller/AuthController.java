package com.runb.api.modules.auth.controller;

import com.runb.api.global.security.RefreshTokenCookie;
import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.LoginRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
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
