package com.runb.api.modules.auth.controller;

import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.SignupEmailCodeRequest;
import com.runb.api.modules.auth.dto.SignupEmailVerifiedResponse;
import com.runb.api.modules.auth.service.SignupEmailService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원가입 이메일 인증 API (모두 인증 불필요)
 * 이메일로 받은 6자리 인증번호를 확인하면 이메일 인증 토큰을 준다. 회원가입(POST /api/members) 때 같이 보낸다.
 * 인증번호 규칙은 아이디·비밀번호 찾기와 같다: 5분 동안 쓸 수 있고, 5번 틀리면 다시 받아야 한다.
 *
 * 실패 응답은 400(형식·인증번호 오류), 409(이미 가입된 이메일), 429(너무 자주 요청)이고, message 에 화면에 보여줄 문구가 온다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth/signup-email")
public class SignupEmailController {

    private final SignupEmailService signupEmailService;

    /**
     * 1단계 — 인증번호 받기
     * 요청: POST /api/auth/signup-email/code (본문: { "email": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "expiresIn": 300, "resendAvailableIn": 60 } }
     * 실패: HTTP 400 (이메일 형식), HTTP 409 (이미 가입된 이메일), HTTP 429 (1분 안에 다시 요청, 이메일 하나에 하루 10번 초과)
     */
    @PostMapping("/code")
    public DataResponse<EmailCodeSentResponse> sendCode(@Valid @RequestBody SignupEmailCodeRequest request) {
        return DataResponse.of(signupEmailService.sendCode(request));
    }

    /**
     * 2단계 — 인증번호 확인
     * 요청: POST /api/auth/signup-email/verify (본문: { "email": "...", "code": "123456" })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "emailVerificationToken": "...", "expiresIn": 1800 } }
     * 실패: HTTP 400 (인증번호가 틀림·만료됨, 5번 틀림)
     */
    @PostMapping("/verify")
    public DataResponse<SignupEmailVerifiedResponse> verifyCode(@Valid @RequestBody EmailCodeVerifyRequest request) {
        return DataResponse.of(signupEmailService.verifyCode(request));
    }
}
