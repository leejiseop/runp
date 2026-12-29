package com.runb.api.modules.auth.oauth;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.runb.api.exception.BadGatewayException;
import com.runb.api.exception.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

/**
 * 카카오 인가 코드 → 사용자 정보
 * 1. 토큰 요청: 인가 코드를 access token 으로 바꾼다. 클라이언트 시크릿이 필요해서 서버에서 한다.
 * 2. 사용자 정보 요청: access token 으로 회원번호·이메일·이메일 인증 여부를 받는다. access token 은 저장하지 않고 버린다.
 *
 * 구글처럼 ID 토큰을 쓰지 않는 이유: 카카오 ID 토큰에는 email_verified 가 없어서 어차피 사용자 정보 요청이 필요하다.
 * 우리 client id·시크릿으로 받은 토큰이므로 다른 앱용 토큰이 섞일 수 없어, ID 토큰의 aud 확인도 필요 없다.
 */
@Slf4j
@Component
public class KakaoOAuthClient {

    private static final String INVALID_GRANT = "invalid_grant";

    private static final String INVALID_CODE_MESSAGE = "카카오 로그인 정보가 올바르지 않거나 만료되었습니다. 다시 로그인해 주세요.";
    private static final String FAILED_MESSAGE = "카카오 로그인을 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.";

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String tokenUri;
    private final String userInfoUri;

    @Autowired
    public KakaoOAuthClient(
            @Value("${oauth.kakao.client-id}") String clientId,
            @Value("${oauth.kakao.client-secret}") String clientSecret,
            @Value("${oauth.kakao.token-uri}") String tokenUri,
            @Value("${oauth.kakao.user-info-uri}") String userInfoUri,
            @Value("${oauth.connect-timeout}") Duration connectTimeout,
            @Value("${oauth.read-timeout}") Duration readTimeout
    ) {
        this(restClient(connectTimeout, readTimeout), clientId, clientSecret, tokenUri, userInfoUri);
    }

    // 테스트에서 카카오 서버 대신 MockRestServiceServer 를 쓰려고 RestClient 를 받는다.
    KakaoOAuthClient(RestClient restClient, String clientId, String clientSecret, String tokenUri, String userInfoUri) {
        this.restClient = restClient;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.tokenUri = tokenUri;
        this.userInfoUri = userInfoUri;
    }

    /**
     * @param redirectUri 인가 코드를 받을 때 쓴 주소. 카카오가 그때 값과 같은지 확인한다
     * @throws UnauthorizedException 인가 코드가 만료됐거나 이미 썼거나 주소가 맞지 않음
     * @throws BadGatewayException   카카오 서버에 연결하지 못했거나 우리 설정(시크릿 등)이 틀림
     */
    public OAuthUserInfo fetchUserInfo(String code, String redirectUri) {
        return toUserInfo(requestUser(requestAccessToken(code, redirectUri)));
    }

    private String requestAccessToken(String code, String redirectUri) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", clientId);
        form.add("redirect_uri", redirectUri);
        form.add("code", code);
        // 콘솔에서 시크릿을 끈 앱은 보내지 않는다
        if (clientSecret != null && !clientSecret.isBlank()) {
            form.add("client_secret", clientSecret);
        }

        KakaoToken token;
        try {
            token = restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KakaoToken.class);
        } catch (RestClientResponseException e) {
            throw toTokenException(e);
        } catch (RestClientException e) {
            log.error("카카오 토큰 요청 실패: {}", e.getMessage());
            throw new BadGatewayException(FAILED_MESSAGE);
        }

        if (token == null || token.accessToken() == null) {
            log.error("카카오 토큰 응답에 access token 이 없습니다.");
            throw new BadGatewayException(FAILED_MESSAGE);
        }
        return token.accessToken();
    }

    // invalid_grant: 코드 만료·재사용, 주소 불일치 → 다시 로그인하면 된다. 그 밖의 오류(invalid_client 등)는 우리 설정 문제다.
    private RuntimeException toTokenException(RestClientResponseException e) {
        if (INVALID_GRANT.equals(readError(e))) {
            log.warn("카카오 토큰 요청 거절: {}", e.getResponseBodyAsString());
            return new UnauthorizedException(INVALID_CODE_MESSAGE);
        }
        log.error("카카오 토큰 요청 오류: status={}, body={}", e.getStatusCode().value(), e.getResponseBodyAsString());
        return new BadGatewayException(FAILED_MESSAGE);
    }

    private String readError(RestClientResponseException e) {
        try {
            KakaoError error = e.getResponseBodyAs(KakaoError.class);
            return error == null ? null : error.error();
        } catch (RuntimeException parseError) {
            return null;
        }
    }

    private KakaoUser requestUser(String accessToken) {
        try {
            KakaoUser user = restClient.get()
                    .uri(userInfoUri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(KakaoUser.class);
            if (user == null || user.id() == null) {
                log.error("카카오 사용자 정보 응답에 회원번호가 없습니다.");
                throw new BadGatewayException(FAILED_MESSAGE);
            }
            return user;
        } catch (RestClientException e) {
            log.error("카카오 사용자 정보 요청 실패: {}", e.getMessage());
            throw new BadGatewayException(FAILED_MESSAGE);
        }
    }

    private OAuthUserInfo toUserInfo(KakaoUser user) {
        KakaoAccount account = user.kakaoAccount();
        String email = account == null ? null : account.email();
        // is_email_valid 가 false 면 그 이메일을 다른 카카오계정이 쓰게 된 것이라, 인증된 값으로 보지 않는다.
        boolean emailVerified = email != null
                && Boolean.TRUE.equals(account.isEmailValid())
                && Boolean.TRUE.equals(account.isEmailVerified());
        return new OAuthUserInfo(OAuthProvider.KAKAO, String.valueOf(user.id()), email, emailVerified);
    }

    private static RestClient restClient(Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    // 카카오 응답 중 필요한 칸만 받는다 (나머지 칸은 무시)
    record KakaoToken(@JsonProperty("access_token") String accessToken) {
        // 토큰 값이 로그에 남지 않도록 toString 에서 가린다.
        @Override
        public String toString() {
            return "KakaoToken[***]";
        }
    }

    record KakaoError(String error) {}

    record KakaoUser(Long id, @JsonProperty("kakao_account") KakaoAccount kakaoAccount) {}

    record KakaoAccount(
            String email,
            @JsonProperty("is_email_valid") Boolean isEmailValid,
            @JsonProperty("is_email_verified") Boolean isEmailVerified
    ) {}
}
