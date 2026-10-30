package com.runb.api.modules.auth.controller;

import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.FindLoginIdCodeRequest;
import com.runb.api.modules.auth.dto.FindLoginIdResponse;
import com.runb.api.modules.auth.dto.PasswordResetCodeRequest;
import com.runb.api.modules.auth.dto.PasswordResetRequest;
import com.runb.api.modules.auth.dto.PasswordResetTokenResponse;
import com.runb.api.modules.auth.service.AccountRecoveryService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 아이디 찾기 · 비밀번호 찾기 API (모두 인증 불필요)
 * 본인 확인은 가입한 이메일로 보낸 6자리 인증번호로 한다. 인증번호는 5분 동안 쓸 수 있고 5번 틀리면 다시 받아야 한다.
 *
 * 실패 응답은 모두 400(형식·인증번호 오류) 또는 429(너무 자주 요청)이고, message 에 화면에 보여줄 문구가 온다.
 * 401 은 쓰지 않는다 — 프론트(authInterceptor)가 401 을 토큰 만료로 보고 재발급을 시도하기 때문이다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AccountRecoveryController {

    private final AccountRecoveryService accountRecoveryService;

    /**
     * 아이디 찾기 1단계 — 인증번호 받기
     * 요청: POST /api/auth/find-login-id/code (본문: { "email": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "expiresIn": 300, "resendAvailableIn": 60 } }
     *       가입된 이메일이 아니어도 같은 응답이다 (메일만 가지 않는다).
     * 실패: HTTP 400 (이메일 형식), HTTP 429 (1분 안에 다시 요청, 이메일 하나에 하루 10번 초과)
     */
    @PostMapping("/find-login-id/code")
    public DataResponse<EmailCodeSentResponse> sendFindLoginIdCode(@Valid @RequestBody FindLoginIdCodeRequest request) {
        return DataResponse.of(accountRecoveryService.sendFindLoginIdCode(request));
    }

    /**
     * 아이디 찾기 2단계 — 인증번호 확인
     * 요청: POST /api/auth/find-login-id (본문: { "email": "...", "code": "123456" })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "loginId": "runner01" } }
     * 실패: HTTP 400 (인증번호가 틀림·만료됨, 5번 틀림)
     */
    @PostMapping("/find-login-id")
    public DataResponse<FindLoginIdResponse> findLoginId(@Valid @RequestBody EmailCodeVerifyRequest request) {
        return DataResponse.of(accountRecoveryService.findLoginId(request));
    }

    /**
     * 비밀번호 찾기 1단계 — 인증번호 받기
     * 요청: POST /api/auth/password-reset/code (본문: { "loginId": "...", "email": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "expiresIn": 300, "resendAvailableIn": 60 } }
     *       아이디와 이메일이 맞지 않아도 같은 응답이다 (메일만 가지 않는다).
     * 실패: HTTP 400 (형식), HTTP 429 (1분 안에 다시 요청, 이메일 하나에 하루 10번 초과)
     */
    @PostMapping("/password-reset/code")
    public DataResponse<EmailCodeSentResponse> sendPasswordResetCode(@Valid @RequestBody PasswordResetCodeRequest request) {
        return DataResponse.of(accountRecoveryService.sendPasswordResetCode(request));
    }

    /**
     * 비밀번호 찾기 2단계 — 인증번호 확인
     * 요청: POST /api/auth/password-reset/verify (본문: { "email": "...", "code": "123456" })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "resetToken": "...", "expiresIn": 600 } }
     * 실패: HTTP 400 (인증번호가 틀림·만료됨, 5번 틀림)
     */
    @PostMapping("/password-reset/verify")
    public DataResponse<PasswordResetTokenResponse> verifyPasswordResetCode(@Valid @RequestBody EmailCodeVerifyRequest request) {
        return DataResponse.of(accountRecoveryService.verifyPasswordResetCode(request));
    }

    /**
     * 비밀번호 찾기 3단계 — 새 비밀번호 저장
     * 요청: POST /api/auth/password-reset (본문: { "resetToken": "...", "newPassword": "..." })
     * 응답: HTTP 204, 본문 없음 — 로그인한 기기는 모두 로그아웃된다. 새 비밀번호로 다시 로그인한다.
     * 실패: HTTP 400 (새 비밀번호가 규칙에 맞지 않음, 재설정 토큰이 만료됐거나 이미 씀)
     */
    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody PasswordResetRequest request) {
        accountRecoveryService.resetPassword(request);
    }
}
