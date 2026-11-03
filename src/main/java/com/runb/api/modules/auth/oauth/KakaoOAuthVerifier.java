package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.UnauthorizedException;
import com.runb.api.modules.auth.repository.OAuthTicketRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 카카오 로그인 표(ticket) 확인
 * 카카오의 사용자 확인은 표를 발급할 때 이미 끝났다 (KakaoOAuthService). 여기서는 표에 담아 둔 사용자 정보를 꺼내기만 한다.
 * 이후 회원 찾기·연동·가입은 구글과 같은 흐름이다 (OAuthLoginService).
 */
@Component
public class KakaoOAuthVerifier implements OAuthVerifier {

    private final OAuthTicketRepository oAuthTicketRepository;
    private final String clientId;

    public KakaoOAuthVerifier(
            OAuthTicketRepository oAuthTicketRepository,
            @Value("${oauth.kakao.client-id}") String clientId
    ) {
        this.oAuthTicketRepository = oAuthTicketRepository;
        this.clientId = clientId;
    }

    @Override
    public OAuthProvider provider() {
        return OAuthProvider.KAKAO;
    }

    @Override
    public boolean isEnabled() {
        return clientId != null && !clientId.isBlank();
    }

    @Override
    public OAuthUserInfo verify(String token) {
        return oAuthTicketRepository.find(OAuthProvider.KAKAO, token)
                .orElseThrow(() -> new UnauthorizedException("카카오 로그인 시간이 지났습니다. 다시 로그인해 주세요."));
    }
}
