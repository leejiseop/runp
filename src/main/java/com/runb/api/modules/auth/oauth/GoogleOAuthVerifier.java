package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.BadGatewayException;
import com.runb.api.exception.UnauthorizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;

/**
 * 구글 ID 토큰 검증 (프론트의 Google Identity Services 버튼이 준 credential)
 * - 서명: 구글 공개키(JWKS)로 확인한다. 공개키는 NimbusJwtDecoder 가 캐시해 두고, 처음과 키가 바뀌었을 때만 받아 온다.
 * - iss: 구글이 발급했는지, aud: 우리 앱(client id)용으로 발급됐는지, exp: 만료되지 않았는지 확인한다.
 *   aud 를 확인하지 않으면 다른 앱용으로 받은 구글 토큰으로도 로그인할 수 있게 된다.
 */
@Slf4j
@Component
public class GoogleOAuthVerifier implements OAuthVerifier {

    // 구글 ID 토큰의 iss 는 둘 중 하나다 (구글 문서)
    private static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");

    private static final String INVALID_TOKEN_MESSAGE = "구글 로그인 정보가 올바르지 않거나 만료되었습니다. 다시 로그인해 주세요.";

    private final String clientId;
    private final NimbusJwtDecoder jwtDecoder;

    @Autowired
    public GoogleOAuthVerifier(
            @Value("${oauth.google.client-id}") String clientId,
            @Value("${oauth.google.jwk-set-uri}") String jwkSetUri,
            @Value("${oauth.connect-timeout}") Duration connectTimeout,
            @Value("${oauth.read-timeout}") Duration readTimeout
    ) {
        this(clientId, NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .restOperations(restTemplate(connectTimeout, readTimeout))
                .build());
    }

    // 테스트에서 구글 공개키 대신 테스트용 키로 검증하려고 디코더를 받는다.
    GoogleOAuthVerifier(String clientId, NimbusJwtDecoder jwtDecoder) {
        this.clientId = clientId;
        this.jwtDecoder = jwtDecoder;
        this.jwtDecoder.setJwtValidator(validator(clientId));
    }

    @Override
    public OAuthProvider provider() {
        return OAuthProvider.GOOGLE;
    }

    @Override
    public boolean isEnabled() {
        return clientId != null && !clientId.isBlank();
    }

    @Override
    public OAuthUserInfo verify(String token) {
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(token);
        } catch (BadJwtException e) {
            // 형식이 틀림, 서명이 맞지 않음, iss·aud·exp 검사에 걸림
            throw new UnauthorizedException(INVALID_TOKEN_MESSAGE);
        } catch (JwtException e) {
            // 구글 공개키를 받아 오지 못한 경우 등 (토큰 문제가 아님)
            log.error("구글 ID 토큰을 검증하지 못했습니다.", e);
            throw new BadGatewayException("구글 로그인을 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.");
        }

        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new UnauthorizedException(INVALID_TOKEN_MESSAGE);
        }
        return new OAuthUserInfo(
                OAuthProvider.GOOGLE,
                subject,
                jwt.getClaimAsString("email"),
                Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))
        );
    }

    private static OAuth2TokenValidator<Jwt> validator(String clientId) {
        return new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                // JwtTimestampValidator 는 (버전에 따라) exp 가 없으면 통과시켜서 exp 가 있는지 따로 확인한다.
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
                new JwtClaimValidator<Object>(JwtClaimNames.ISS, iss -> iss != null && ISSUERS.contains(iss.toString())),
                new JwtClaimValidator<Collection<String>>(JwtClaimNames.AUD, aud -> aud != null && aud.contains(clientId))
        );
    }

    private static RestTemplate restTemplate(Duration connectTimeout, Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        return new RestTemplate(requestFactory);
    }
}
