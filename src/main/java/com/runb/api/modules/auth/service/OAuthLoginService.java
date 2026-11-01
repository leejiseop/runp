package com.runb.api.modules.auth.service;

import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.OAuthLoginRequest;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.auth.oauth.OAuthVerifierRegistry;
import com.runb.api.modules.member.entity.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 소셜 로그인 (구글, 이후 애플·카카오). 로그인과 가입이 한 흐름이다.
 * 1. 제공사별 OAuthVerifier 로 토큰을 검증해 사용자 정보를 꺼낸다.
 * 2. 회원을 찾거나 연동·가입한다 (OAuthAccountService, 한 트랜잭션).
 * 3. 아이디 로그인과 같은 access/refresh token 을 발급한다 (AuthService).
 *
 * 토큰 검증은 제공사 공개키를 받아 올 수 있어서(네트워크) DB 트랜잭션 밖에서 한다 → 이 클래스에는 @Transactional 을 붙이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class OAuthLoginService {

    private final OAuthVerifierRegistry oAuthVerifierRegistry;
    private final OAuthAccountService oAuthAccountService;
    private final AuthService authService;

    /** @param providerName 경로 값 (예: google) */
    public AuthResult<LoginResponse> login(String providerName, OAuthLoginRequest request) {
        OAuthProvider provider = OAuthProvider.from(providerName);
        OAuthUserInfo userInfo = oAuthVerifierRegistry.get(provider).verify(request.token());
        Member member = oAuthAccountService.findOrSignup(userInfo, request.agreedTerms());
        return authService.completeLogin(member);
    }
}
