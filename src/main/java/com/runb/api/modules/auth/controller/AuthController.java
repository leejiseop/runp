package com.runb.api.modules.auth.controller;

import com.runb.api.modules.auth.dto.LoginRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.RefreshRequest;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 · 토큰 재발급 · 로그아웃 API
 * 로그인 후 다른 API 는 Authorization: Bearer {accessToken} 헤더를 붙여 호출한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * 로그인 (인증 불필요)
     * 요청: POST /api/auth/login (본문: { "loginId": "...", "password": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": LoginResponse }
     * 실패: HTTP 401 (아이디가 없거나 비밀번호가 틀림)
     */
    @PostMapping("/login")
    public DataResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return DataResponse.of(response);
    }

    /**
     * access token 재발급 (인증 불필요, refresh token 으로 확인)
     * 요청: POST /api/auth/refresh (본문: { "refreshToken": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": TokenResponse } — refresh token 도 새 값으로 바뀐다
     * 실패: HTTP 401 (만료·위조·이미 쓴 토큰, 로그아웃한 경우) → 프론트는 다시 로그인시킨다
     */
    @PostMapping("/refresh")
    public DataResponse<TokenResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        TokenResponse response = authService.refresh(request);
        return DataResponse.of(response);
    }

    /**
     * 로그아웃 (access token 필요)
     * 요청: POST /api/auth/logout (헤더: Authorization: Bearer {accessToken})
     * 응답: HTTP 204, 본문 없음
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Long memberId) {
        authService.logout(memberId);
    }
}
