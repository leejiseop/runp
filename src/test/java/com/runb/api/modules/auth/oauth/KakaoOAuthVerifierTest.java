package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.UnauthorizedException;
import com.runb.api.modules.auth.repository.OAuthTicketRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KakaoOAuthVerifierTest {

    @Mock
    private OAuthTicketRepository oAuthTicketRepository;

    @Test
    void 표에_담아_둔_사용자_정보를_돌려준다() {
        OAuthUserInfo userInfo = new OAuthUserInfo(OAuthProvider.KAKAO, "123", "runner@kakao.com", true);
        when(oAuthTicketRepository.find(OAuthProvider.KAKAO, "ticket")).thenReturn(Optional.of(userInfo));

        assertThat(new KakaoOAuthVerifier(oAuthTicketRepository, "rest-key").verify("ticket")).isEqualTo(userInfo);
    }

    @Test
    void 표가_없거나_만료됐으면_401() {
        when(oAuthTicketRepository.find(OAuthProvider.KAKAO, "ticket")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new KakaoOAuthVerifier(oAuthTicketRepository, "rest-key").verify("ticket"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("카카오 로그인 시간이 지났습니다. 다시 로그인해 주세요.");
    }

    @Test
    void client_id_설정이_없으면_사용하지_않는다() {
        assertThat(new KakaoOAuthVerifier(oAuthTicketRepository, "rest-key").isEnabled()).isTrue();
        assertThat(new KakaoOAuthVerifier(oAuthTicketRepository, "").isEnabled()).isFalse();
    }
}
