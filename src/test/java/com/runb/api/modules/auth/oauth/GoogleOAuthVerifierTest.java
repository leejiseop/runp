package com.runb.api.modules.auth.oauth;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.runb.api.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 구글 공개키 대신 테스트용 RSA 키로 서명한 ID 토큰으로 검증 규칙(서명·iss·aud·exp)을 확인한다.
 */
class GoogleOAuthVerifierTest {

    private static final String CLIENT_ID = "runp-test.apps.googleusercontent.com";

    private static RSAKey googleKey;
    private static RSAKey otherKey;

    @BeforeAll
    static void generateKeys() throws Exception {
        googleKey = new RSAKeyGenerator(2048).generate();
        otherKey = new RSAKeyGenerator(2048).generate();
    }

    private GoogleOAuthVerifier verifier(String clientId) throws Exception {
        return new GoogleOAuthVerifier(clientId, NimbusJwtDecoder.withPublicKey(googleKey.toRSAPublicKey()).build());
    }

    private static JwtClaimsSet.Builder validClaims() {
        Instant now = Instant.now();
        return JwtClaimsSet.builder()
                .issuer("https://accounts.google.com")
                .audience(List.of(CLIENT_ID))
                .subject("google-sub-123")
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofHours(1)))
                .claim("email", "runner@gmail.com")
                .claim("email_verified", true);
    }

    private static String sign(RSAKey key, UnaryOperator<JwtClaimsSet.Builder> claims) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.apply(validClaims()).build())).getTokenValue();
    }

    @Test
    void 우리_앱용으로_구글이_서명한_토큰이면_sub_와_이메일을_꺼낸다() throws Exception {
        OAuthUserInfo userInfo = verifier(CLIENT_ID).verify(sign(googleKey, claims -> claims));

        assertThat(userInfo.provider()).isEqualTo(OAuthProvider.GOOGLE);
        assertThat(userInfo.providerId()).isEqualTo("google-sub-123");
        assertThat(userInfo.email()).isEqualTo("runner@gmail.com");
        assertThat(userInfo.emailVerified()).isTrue();
    }

    @Test
    void iss_가_스킴_없는_accounts_google_com_이어도_통과한다() throws Exception {
        OAuthUserInfo userInfo = verifier(CLIENT_ID).verify(sign(googleKey, claims -> claims.issuer("accounts.google.com")));

        assertThat(userInfo.providerId()).isEqualTo("google-sub-123");
    }

    @Test
    void 이메일_인증을_하지_않은_계정이면_emailVerified_는_false() throws Exception {
        OAuthUserInfo userInfo = verifier(CLIENT_ID).verify(sign(googleKey, claims -> claims.claim("email_verified", false)));

        assertThat(userInfo.emailVerified()).isFalse();
    }

    @Test
    void 다른_앱용으로_발급된_토큰이면_401() throws Exception {
        String token = sign(googleKey, claims -> claims.audience(List.of("other-app.apps.googleusercontent.com")));

        assertThatThrownBy(() -> verifier(CLIENT_ID).verify(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void 구글이_발급하지_않은_토큰이면_401() throws Exception {
        String token = sign(googleKey, claims -> claims.issuer("https://evil.example.com"));

        assertThatThrownBy(() -> verifier(CLIENT_ID).verify(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void 만료된_토큰이면_401() throws Exception {
        Instant past = Instant.now().minus(Duration.ofHours(2));
        String token = sign(googleKey, claims -> claims.issuedAt(past).expiresAt(past.plus(Duration.ofMinutes(30))));

        assertThatThrownBy(() -> verifier(CLIENT_ID).verify(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void 구글_공개키가_아닌_키로_서명한_토큰이면_401() throws Exception {
        String token = sign(otherKey, claims -> claims);

        assertThatThrownBy(() -> verifier(CLIENT_ID).verify(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void JWT_형식이_아니면_401() throws Exception {
        assertThatThrownBy(() -> verifier(CLIENT_ID).verify("not-a-jwt"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void client_id_설정이_없으면_사용하지_않는다() throws Exception {
        assertThat(verifier(CLIENT_ID).isEnabled()).isTrue();
        assertThat(verifier("").isEnabled()).isFalse();
    }
}
