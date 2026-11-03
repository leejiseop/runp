package com.runb.api.modules.auth.service;

import com.runb.api.exception.UnauthorizedException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.LoginRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.repository.RefreshTokenRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    // 아이디가 없는지, 비밀번호가 틀렸는지 구분해서 알려주지 않는다 (가입된 아이디를 알아내지 못하게).
    private static final String LOGIN_FAILED_MESSAGE = "아이디 또는 비밀번호가 올바르지 않습니다.";
    private static final String REFRESH_FAILED_MESSAGE = "로그인이 만료되었습니다. 다시 로그인해 주세요.";

    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProvider jwtProvider;
    private final PasswordEncoder passwordEncoder;

    /**
     * 로그인: 아이디·비밀번호 확인 → access/refresh token 발급
     * refresh token 은 Redis 에 저장해서 재발급·로그아웃 때 비교한다.
     */
    public AuthResult<LoginResponse> login(LoginRequest request) {
        Member member = memberRepository.findByLoginIdAndDeletedAtIsNull(request.loginId())
                // 소셜 로그인으로 가입해 비밀번호가 없는 회원은 아이디로 로그인할 수 없다.
                .filter(Member::hasPassword)
                .filter(found -> passwordEncoder.matches(request.password(), found.getPassword()))
                .orElseThrow(() -> new UnauthorizedException(LOGIN_FAILED_MESSAGE));

        return completeLogin(member);
    }

    /**
     * 본인 확인을 마친 회원에게 토큰을 발급한다 (아이디 로그인, 소셜 로그인 OAuthLoginService 가 같이 쓴다).
     * 응답 모양도 같다 → 프론트는 로그인 방식과 상관없이 같은 처리를 한다.
     */
    public AuthResult<LoginResponse> completeLogin(Member member) {
        AuthResult<TokenResponse> tokens = issueTokens(member.getId());
        return new AuthResult<>(LoginResponse.of(tokens.body(), member), tokens.refreshToken());
    }

    /**
     * access token 재발급: Redis 에 저장된 것과 같은 refresh token 일 때만 새 토큰 쌍을 발급한다.
     * 재발급할 때마다 refresh token 도 새 값으로 바꾼다 → 한 번 쓴 refresh token 은 다시 쓸 수 없다.
     *
     * @param refreshToken 쿠키로 받은 refresh token. 쿠키가 없으면 null
     */
    public AuthResult<TokenResponse> refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException(REFRESH_FAILED_MESSAGE);
        }
        Long memberId = parseRefreshToken(refreshToken);

        // 로그아웃했거나, 다른 기기에서 다시 로그인했거나, 이미 한 번 쓴 토큰이면 저장된 값과 다르다.
        boolean matches = refreshTokenRepository.findByMemberId(memberId)
                .map(saved -> saved.equals(refreshToken))
                .orElse(false);
        if (!matches) {
            throw new UnauthorizedException(REFRESH_FAILED_MESSAGE);
        }

        if (!memberRepository.existsByIdAndDeletedAtIsNull(memberId)) {
            refreshTokenRepository.deleteByMemberId(memberId);
            throw new UnauthorizedException(REFRESH_FAILED_MESSAGE);
        }

        return issueTokens(memberId);
    }

    /** 로그아웃: refresh token 을 지운다. 이미 발급된 access token 은 남은 수명(최대 30분)이 지나면 만료된다. */
    public void logout(Long memberId) {
        refreshTokenRepository.deleteByMemberId(memberId);
    }

    private AuthResult<TokenResponse> issueTokens(Long memberId) {
        String accessToken = jwtProvider.createAccessToken(memberId);
        String refreshToken = jwtProvider.createRefreshToken(memberId);
        refreshTokenRepository.save(memberId, refreshToken, jwtProvider.getRefreshTokenExpiration());

        return new AuthResult<>(TokenResponse.of(accessToken, jwtProvider.getAccessTokenExpiration()), refreshToken);
    }

    private Long parseRefreshToken(String refreshToken) {
        try {
            return jwtProvider.parseRefreshToken(refreshToken);
        } catch (JwtException e) {
            throw new UnauthorizedException(REFRESH_FAILED_MESSAGE);
        }
    }
}
