package com.runb.api.modules.member.controller;

import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.dto.PasswordChangeRequest;
import com.runb.api.modules.member.service.MemberService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members")
public class MemberController {

    private final MemberService memberService;

    /**
     * 회원가입 (인증 불필요)
     * 요청: POST /api/members (본문: { loginId, password, email, emailVerificationToken, phone, agreedTerms })
     *   - emailVerificationToken: 먼저 이메일 인증(POST /api/auth/signup-email/code → /verify)을 마치고 받은 토큰
     *     이메일 인증을 꺼 두었으면(signup.email-verification-enabled=false) 보내지 않아도 된다
     * 응답: HTTP 201 + MemberSignupResponse
     * 실패: HTTP 400 (형식, 이메일 인증을 하지 않았거나 만료됨, 필수 약관 미동의), HTTP 409 (아이디·이메일 중복)
     */
    @PostMapping
    public ResponseEntity<DataResponse<MemberSignupResponse>> signup(
            @Valid @RequestBody MemberSignupRequest request
    ) {
        MemberSignupResponse response = memberService.signup(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(DataResponse.of(StatusCode.CREATED, response));
    }

    /**
     * 비밀번호 변경 (access token 필요)
     * 요청: PATCH /api/members/me/password (본문: { "currentPassword": "...", "newPassword": "..." })
     * 응답: HTTP 204, 본문 없음
     * 실패: HTTP 400 (현재 비밀번호가 틀림, 새 비밀번호가 규칙에 맞지 않거나 현재와 같음)
     */
    @PatchMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody PasswordChangeRequest request
    ) {
        memberService.changePassword(memberId, request);
    }

    /**
     * 회원 탈퇴 (access token 필요)
     * 요청: DELETE /api/members/me (본문: { "password": "..." })
     * 응답: HTTP 204, 본문 없음 — 참가 중인 모임에서 모두 나가고, 개인정보는 마스킹되고 로그인이 끊긴다. 작성한 코스·후기 등은 남는다.
     * 실패: HTTP 400 (비밀번호가 틀림)
     */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody MemberWithdrawRequest request
    ) {
        memberService.withdraw(memberId, request);
    }

}
