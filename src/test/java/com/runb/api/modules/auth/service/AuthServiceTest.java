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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Duration ACCESS_TTL = Duration.ofMinutes(30);
    private static final Duration REFRESH_TTL = Duration.ofDays(14);

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private final JwtProvider jwtProvider = new JwtProvider("test-secret-for-auth-service-0123456789", ACCESS_TTL, REFRESH_TTL);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(memberRepository, refreshTokenRepository, jwtProvider, passwordEncoder);
    }

    private Member member() {
        return Member.builder()
                .id(1L)
                .loginId("runner01")
                .password(passwordEncoder.encode("runP@1234"))
                .email("runner@runp.kr")
                .phone("01012345678")
                .build();
    }

    @Test
    void 아이디와_비밀번호가_맞으면_토큰을_발급하고_refresh_token_을_저장한다() {
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(Optional.of(member()));

        AuthResult<LoginResponse> result = authService.login(new LoginRequest("runner01", "runP@1234"));

        LoginResponse response = result.body();
        TokenResponse token = response.token();
        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(jwtProvider.parseAccessToken(token.accessToken())).isEqualTo(1L);
        assertThat(token.accessTokenExpiresIn()).isEqualTo(ACCESS_TTL.toSeconds());
        assertThat(jwtProvider.parseRefreshToken(result.refreshToken())).isEqualTo(1L);
        assertThat(response.member().loginId()).isEqualTo("runner01");
        assertThat(response.member().email()).isEqualTo("runner@runp.kr");
        verify(refreshTokenRepository).save(1L, result.refreshToken(), REFRESH_TTL);
    }

    @Test
    void 비밀번호가_틀리면_401() {
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(Optional.of(member()));

        assertThatThrownBy(() -> authService.login(new LoginRequest("runner01", "wrong@1234")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("아이디 또는 비밀번호가 올바르지 않습니다.");
        verify(refreshTokenRepository, never()).save(anyLong(), anyString(), any());
    }

    @Test
    void 없는_아이디도_비밀번호가_틀린_것과_같은_메시지로_401() {
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("nobody")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody", "runP@1234")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("아이디 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void 소셜_가입으로_비밀번호가_없는_회원은_아이디로_로그인할_수_없다() {
        Member socialMember = Member.builder().id(2L).loginId("google_3f9a0c1b7e2d").email("runner@gmail.com").build();
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("google_3f9a0c1b7e2d")).thenReturn(Optional.of(socialMember));

        assertThatThrownBy(() -> authService.login(new LoginRequest("google_3f9a0c1b7e2d", "runP@1234")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("아이디 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void 본인_확인을_마친_회원에게_아이디_로그인과_같은_모양으로_토큰을_발급한다() {
        AuthResult<LoginResponse> result = authService.completeLogin(member());

        assertThat(jwtProvider.parseAccessToken(result.body().token().accessToken())).isEqualTo(1L);
        assertThat(result.body().member().email()).isEqualTo("runner@runp.kr");
        assertThat(result.body().member().hasPassword()).isTrue();
        verify(refreshTokenRepository).save(1L, result.refreshToken(), REFRESH_TTL);
    }

    @Test
    void 저장된_refresh_token_이면_새_토큰을_발급하고_refresh_token_을_교체한다() {
        String oldRefreshToken = jwtProvider.createRefreshToken(1L);
        when(refreshTokenRepository.findByMemberId(1L)).thenReturn(Optional.of(oldRefreshToken));
        when(memberRepository.existsByIdAndDeletedAtIsNull(1L)).thenReturn(true);

        AuthResult<TokenResponse> result = authService.refresh(oldRefreshToken);

        assertThat(jwtProvider.parseAccessToken(result.body().accessToken())).isEqualTo(1L);
        assertThat(result.refreshToken()).isNotEqualTo(oldRefreshToken);
        verify(refreshTokenRepository).save(1L, result.refreshToken(), REFRESH_TTL);
    }

    @Test
    void 이미_교체된_refresh_token_으로_재발급하면_401() {
        String usedRefreshToken = jwtProvider.createRefreshToken(1L);
        when(refreshTokenRepository.findByMemberId(1L)).thenReturn(Optional.of(jwtProvider.createRefreshToken(1L)));

        assertThatThrownBy(() -> authService.refresh(usedRefreshToken))
                .isInstanceOf(UnauthorizedException.class);
        verify(refreshTokenRepository, never()).save(anyLong(), anyString(), any());
    }

    @Test
    void 로그아웃한_뒤_refresh_token_으로_재발급하면_401() {
        String refreshToken = jwtProvider.createRefreshToken(1L);
        when(refreshTokenRepository.findByMemberId(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(refreshToken))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_token_쿠키가_없으면_401() {
        assertThatThrownBy(() -> authService.refresh(null))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.refresh(""))
                .isInstanceOf(UnauthorizedException.class);
        verify(refreshTokenRepository, never()).findByMemberId(anyLong());
    }

    @Test
    void access_token_이나_위조된_토큰으로_재발급하면_401() {
        assertThatThrownBy(() -> authService.refresh(jwtProvider.createAccessToken(1L)))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> authService.refresh("not-a-jwt"))
                .isInstanceOf(UnauthorizedException.class);
        verify(refreshTokenRepository, never()).findByMemberId(anyLong());
    }

    @Test
    void 탈퇴한_회원은_재발급하지_않고_refresh_token_을_지운다() {
        String refreshToken = jwtProvider.createRefreshToken(1L);
        when(refreshTokenRepository.findByMemberId(1L)).thenReturn(Optional.of(refreshToken));
        when(memberRepository.existsByIdAndDeletedAtIsNull(1L)).thenReturn(false);

        assertThatThrownBy(() -> authService.refresh(refreshToken))
                .isInstanceOf(UnauthorizedException.class);
        verify(refreshTokenRepository).deleteByMemberId(1L);
    }

    @Test
    void 로그아웃하면_refresh_token_을_지운다() {
        authService.logout(1L);

        verify(refreshTokenRepository).deleteByMemberId(1L);
    }
}
