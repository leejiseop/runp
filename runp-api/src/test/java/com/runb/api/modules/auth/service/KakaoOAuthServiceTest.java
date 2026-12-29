package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.UnauthorizedException;
import com.runb.api.modules.auth.dto.KakaoCodeRequest;
import com.runb.api.modules.auth.dto.OAuthTicketResponse;
import com.runb.api.modules.auth.oauth.KakaoOAuthClient;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.auth.oauth.OAuthVerifierRegistry;
import com.runb.api.modules.auth.repository.OAuthTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KakaoOAuthServiceTest {

    private static final String REDIRECT_URI = "http://localhost:5173/oauth/kakao/callback";
    private static final KakaoCodeRequest REQUEST = new KakaoCodeRequest("code-1", REDIRECT_URI);

    @Mock
    private OAuthVerifierRegistry oAuthVerifierRegistry;

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private OAuthTicketRepository oAuthTicketRepository;

    private KakaoOAuthService kakaoOAuthService;

    @BeforeEach
    void setUp() {
        kakaoOAuthService = new KakaoOAuthService(oAuthVerifierRegistry, kakaoOAuthClient, oAuthTicketRepository);
    }

    @Test
    void 인가_코드로_확인한_사용자를_저장하고_10분짜리_표를_준다() {
        OAuthUserInfo userInfo = new OAuthUserInfo(OAuthProvider.KAKAO, "123", "runner@kakao.com", true);
        when(kakaoOAuthClient.fetchUserInfo("code-1", REDIRECT_URI)).thenReturn(userInfo);

        OAuthTicketResponse response = kakaoOAuthService.issueTicket(REQUEST);

        verify(oAuthTicketRepository).save(response.token(), userInfo, Duration.ofMinutes(10));
        assertThat(response.expiresIn()).isEqualTo(600);
    }

    @Test
    void 카카오_설정이_없으면_400_이고_카카오를_부르지_않는다() {
        when(oAuthVerifierRegistry.get(OAuthProvider.KAKAO)).thenThrow(new BadRequestException("지원하지 않는 로그인 방식입니다."));

        assertThatThrownBy(() -> kakaoOAuthService.issueTicket(REQUEST)).isInstanceOf(BadRequestException.class);
        verify(kakaoOAuthClient, never()).fetchUserInfo(anyString(), anyString());
    }

    @Test
    void 인가_코드가_틀리면_표를_만들지_않는다() {
        when(kakaoOAuthClient.fetchUserInfo("code-1", REDIRECT_URI)).thenThrow(new UnauthorizedException("만료"));

        assertThatThrownBy(() -> kakaoOAuthService.issueTicket(REQUEST)).isInstanceOf(UnauthorizedException.class);
        verify(oAuthTicketRepository, never()).save(anyString(), any(), any());
    }
}
