package com.runb.api.modules.auth.service;

import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 게스트로 로그인 (시연용): 임의의 계정을 새로 만들고, 아이디 로그인과 같은 access/refresh token 을 발급한다.
 * 가입이 끝나 커밋된 뒤에 토큰을 발급하도록 이 클래스에는 @Transactional 을 붙이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class GuestLoginService {

    private final MemberService memberService;
    private final AuthService authService;

    public AuthResult<LoginResponse> login() {
        return authService.completeLogin(memberService.guestSignup());
    }
}
