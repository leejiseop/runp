package com.runb.api.modules.auth.service;

import com.runb.api.modules.auth.dto.KakaoCodeRequest;
import com.runb.api.modules.auth.dto.OAuthTicketResponse;
import com.runb.api.modules.auth.oauth.KakaoOAuthClient;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.auth.oauth.OAuthVerifierRegistry;
import com.runb.api.modules.auth.repository.OAuthTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * 카카오 인가 코드 → 로그인 표(ticket)
 * 카카오는 인가 코드 방식이고, 코드는 한 번만 쓸 수 있으며 교환에 클라이언트 시크릿이 필요하다.
 * 그래서 서버가 코드로 사용자를 확인한 뒤 표를 주고, 프론트는 구글 ID 토큰과 똑같이 그 표로 로그인한다 (OAuthLoginService).
 * → 처음 로그인이면 404 → 약관 동의 → 같은 표로 다시 요청하는 흐름을 구글과 같이 쓴다.
 *
 * DB 를 쓰지 않아서 @Transactional 을 붙이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class KakaoOAuthService {

    // 인가 코드를 받은 뒤 약관을 읽고 동의할 시간
    static final Duration TICKET_TTL = Duration.ofMinutes(10);

    private final OAuthVerifierRegistry oAuthVerifierRegistry;
    private final KakaoOAuthClient kakaoOAuthClient;
    private final OAuthTicketRepository oAuthTicketRepository;

    public OAuthTicketResponse issueTicket(KakaoCodeRequest request) {
        oAuthVerifierRegistry.get(OAuthProvider.KAKAO); // 설정(client id)이 없으면 400

        OAuthUserInfo userInfo = kakaoOAuthClient.fetchUserInfo(request.code(), request.redirectUri());

        String ticket = UUID.randomUUID().toString(); // SecureRandom 으로 만든 122비트 난수
        oAuthTicketRepository.save(ticket, userInfo, TICKET_TTL);
        return OAuthTicketResponse.of(ticket, TICKET_TTL);
    }
}
