package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.BadGatewayException;
import com.runb.api.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoOAuthClientTest {

    private static final String TOKEN_URI = "https://kauth.test/oauth/token";
    private static final String USER_URI = "https://kapi.test/v2/user/me";
    private static final String REDIRECT_URI = "http://localhost:5173/oauth/kakao/callback";

    private MockRestServiceServer server;
    private RestClient restClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        restClient = builder.build();
    }

    private KakaoOAuthClient client(String clientSecret) {
        return new KakaoOAuthClient(restClient, "rest-key", clientSecret, TOKEN_URI, USER_URI);
    }

    private void tokenSucceeds() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withSuccess("""
                {"token_type":"bearer","access_token":"kakao-access","expires_in":21599,"refresh_token":"r"}
                """, MediaType.APPLICATION_JSON));
    }

    private void userResponds(String body) {
        server.expect(requestTo(USER_URI)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private OAuthUserInfo fetch() {
        return client("secret").fetchUserInfo("code-1", REDIRECT_URI);
    }

    @Test
    void 인가_코드를_시크릿과_함께_토큰으로_바꾸고_그_토큰으로_사용자_정보를_받는다() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", "rest-key");
        form.add("redirect_uri", REDIRECT_URI);
        form.add("code", "code-1");
        form.add("client_secret", "secret");
        server.expect(requestTo(TOKEN_URI))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formData(form))
                .andRespond(withSuccess("{\"access_token\":\"kakao-access\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_URI))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer kakao-access"))
                .andRespond(withSuccess("""
                        {"id":123456789,"connected_at":"2026-11-02T00:00:00Z","kakao_account":{
                          "email_needs_agreement":false,"is_email_valid":true,"is_email_verified":true,"email":"runner@kakao.com"}}
                        """, MediaType.APPLICATION_JSON));

        OAuthUserInfo userInfo = fetch();

        assertThat(userInfo).isEqualTo(new OAuthUserInfo(OAuthProvider.KAKAO, "123456789", "runner@kakao.com", true));
        server.verify();
    }

    @Test
    void 콘솔에서_시크릿을_끈_앱은_시크릿을_보내지_않는다() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", "rest-key");
        form.add("redirect_uri", REDIRECT_URI);
        form.add("code", "code-1");
        server.expect(requestTo(TOKEN_URI))
                .andExpect(content().formData(form))
                .andRespond(withSuccess("{\"access_token\":\"kakao-access\"}", MediaType.APPLICATION_JSON));
        userResponds("{\"id\":1}");

        client("").fetchUserInfo("code-1", REDIRECT_URI);

        server.verify();
    }

    @Test
    void 이메일이_인증되지_않았으면_emailVerified_는_false() {
        tokenSucceeds();
        userResponds("""
                {"id":1,"kakao_account":{"is_email_valid":true,"is_email_verified":false,"email":"runner@kakao.com"}}
                """);

        assertThat(fetch().emailVerified()).isFalse();
    }

    @Test
    void 다른_계정이_쓰게_된_이메일이면_emailVerified_는_false() {
        tokenSucceeds();
        userResponds("""
                {"id":1,"kakao_account":{"is_email_valid":false,"is_email_verified":true,"email":"runner@kakao.com"}}
                """);

        assertThat(fetch().emailVerified()).isFalse();
    }

    @Test
    void 이메일_제공에_동의하지_않았으면_이메일_없이_돌려준다() {
        tokenSucceeds();
        userResponds("{\"id\":1,\"kakao_account\":{\"email_needs_agreement\":true}}");

        OAuthUserInfo userInfo = fetch();

        assertThat(userInfo.providerId()).isEqualTo("1");
        assertThat(userInfo.email()).isNull();
        assertThat(userInfo.emailVerified()).isFalse();
    }

    @Test
    void 인가_코드가_만료됐거나_이미_썼으면_401() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_grant\",\"error_description\":\"authorization code not found\",\"error_code\":\"KOE320\"}"));

        assertThatThrownBy(this::fetch).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void 시크릿이_틀리는_등_우리_설정_문제면_502() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_client\",\"error_code\":\"KOE010\"}"));

        assertThatThrownBy(this::fetch).isInstanceOf(BadGatewayException.class);
    }

    @Test
    void 토큰_요청이_타임아웃이면_502() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withException(new IOException("timeout")));

        assertThatThrownBy(this::fetch).isInstanceOf(BadGatewayException.class);
    }

    @Test
    void 토큰_응답에_access_token_이_없으면_502() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(this::fetch).isInstanceOf(BadGatewayException.class);
    }

    @Test
    void 사용자_정보_요청이_실패하면_502() {
        tokenSucceeds();
        server.expect(requestTo(USER_URI)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(this::fetch).isInstanceOf(BadGatewayException.class);
    }

    @Test
    void 사용자_정보에_회원번호가_없으면_502() {
        tokenSucceeds();
        userResponds("{}");

        assertThatThrownBy(this::fetch).isInstanceOf(BadGatewayException.class);
    }
}
