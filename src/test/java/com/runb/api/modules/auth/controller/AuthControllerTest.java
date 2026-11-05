package com.runb.api.modules.auth.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.NotFoundException;
import com.runb.api.exception.UnauthorizedException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.global.security.RefreshTokenCookie;
import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.KakaoCodeRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.OAuthLoginRequest;
import com.runb.api.modules.auth.dto.OAuthTicketResponse;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.modules.auth.service.GuestLoginService;
import com.runb.api.modules.auth.service.KakaoOAuthService;
import com.runb.api.modules.auth.service.OAuthLoginService;
import com.runb.api.modules.terms.entity.TermsType;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtProvider.class, RefreshTokenCookie.class})
@TestPropertySource(properties = {
        "jwt.secret=test-secret-for-auth-controller-0123456789",
        "jwt.refresh-token-expiration=14d",
        "jwt.refresh-cookie.secure=true",
        "jwt.refresh-cookie.same-site=Lax"
})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private OAuthLoginService oAuthLoginService;

    @MockitoBean
    private KakaoOAuthService kakaoOAuthService;

    @MockitoBean
    private GuestLoginService guestLoginService;

    private static final String LOGIN_BODY = """
            { "loginId": "runner01", "password": "runP@1234" }
            """;

    @Test
    void 아이디와_비밀번호로_로그인하면_200과_access_token_을_돌려주고_refresh_token_은_HttpOnly_쿠키로_준다() throws Exception {
        TokenResponse token = TokenResponse.of("access", Duration.ofMinutes(30));
        when(authService.login(any())).thenReturn(new AuthResult<>(
                new LoginResponse(token, new LoginResponse.MemberInfo(1L, "runner01", "runner@runp.kr", true)),
                "refresh"
        ));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.token.accessToken").value("access"))
                .andExpect(jsonPath("$.data.token.accessTokenExpiresIn").value(1800))
                .andExpect(jsonPath("$.data.token.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.data.member.loginId").value("runner01"))
                .andExpect(jsonPath("$.data.member.password").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token=refresh"),
                        containsString("Path=/api/auth"),
                        containsString("Max-Age=1209600"),
                        containsString("HttpOnly"),
                        containsString("Secure"),
                        containsString("SameSite=Lax")
                )));
    }

    @Test
    void 아이디가_비어_있으면_400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY.replace("runner01", "")))
                .andExpect(status().isBadRequest());
        verify(authService, never()).login(any());
    }

    @Test
    void 로그인에_실패하면_401과_메시지를_돌려주고_쿠키를_주지_않는다() throws Exception {
        when(authService.login(any())).thenThrow(new UnauthorizedException("아이디 또는 비밀번호가 올바르지 않습니다."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 게스트_로그인은_본문과_로그인_없이_호출하고_아이디_로그인과_같은_응답과_refresh_token_쿠키를_받는다() throws Exception {
        TokenResponse token = TokenResponse.of("access", Duration.ofMinutes(30));
        when(guestLoginService.login()).thenReturn(new AuthResult<>(
                new LoginResponse(token, new LoginResponse.MemberInfo(1L, "guest_3f9a0c1b7e2d", "guest_3f9a0c1b7e2d@runp.com", true)),
                "refresh"
        ));

        mockMvc.perform(post("/api/auth/guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token.accessToken").value("access"))
                .andExpect(jsonPath("$.data.member.loginId").value("guest_3f9a0c1b7e2d"))
                .andExpect(jsonPath("$.data.member.hasPassword").value(true))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token=refresh"),
                        containsString("HttpOnly")
                )));
    }

    @Test
    void 구글_로그인은_로그인_없이_호출하고_아이디_로그인과_같은_응답과_refresh_token_쿠키를_받는다() throws Exception {
        TokenResponse token = TokenResponse.of("access", Duration.ofMinutes(30));
        when(oAuthLoginService.login(eq("google"), any())).thenReturn(new AuthResult<>(
                new LoginResponse(token, new LoginResponse.MemberInfo(2L, "google_3f9a0c1b7e2d", "runner@gmail.com", false)),
                "refresh"
        ));

        mockMvc.perform(post("/api/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"token\": \"google-id-token\", \"agreedTerms\": [\"SERVICE\"] }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token.accessToken").value("access"))
                .andExpect(jsonPath("$.data.member.email").value("runner@gmail.com"))
                .andExpect(jsonPath("$.data.member.hasPassword").value(false))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token=refresh"),
                        containsString("HttpOnly")
                )));

        ArgumentCaptor<OAuthLoginRequest> request = ArgumentCaptor.forClass(OAuthLoginRequest.class);
        verify(oAuthLoginService).login(eq("google"), request.capture());
        assertThat(request.getValue().token()).isEqualTo("google-id-token");
        assertThat(request.getValue().agreedTerms()).containsExactly(TermsType.SERVICE);
    }

    @Test
    void 가입되지_않은_구글_계정이면_404와_메시지를_돌려주고_쿠키를_주지_않는다() throws Exception {
        when(oAuthLoginService.login(eq("google"), any()))
                .thenThrow(new NotFoundException("가입되지 않은 계정입니다. 약관에 동의하고 가입해 주세요."));

        mockMvc.perform(post("/api/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"token\": \"google-id-token\" }"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("가입되지 않은 계정입니다. 약관에 동의하고 가입해 주세요."))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 구글_토큰이_비어_있으면_400() throws Exception {
        mockMvc.perform(post("/api/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"token\": \"\" }"))
                .andExpect(status().isBadRequest());
        verify(oAuthLoginService, never()).login(any(), any());
    }

    @Test
    void 카카오_인가_코드는_로그인_없이_보내고_로그인_표를_받는다() throws Exception {
        when(kakaoOAuthService.issueTicket(any())).thenReturn(OAuthTicketResponse.of("ticket", Duration.ofMinutes(10)));

        mockMvc.perform(post("/api/auth/oauth/kakao/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"code\": \"kakao-code\", \"redirectUri\": \"http://localhost:5173/oauth/kakao/callback\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value("ticket"))
                .andExpect(jsonPath("$.data.expiresIn").value(600))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        ArgumentCaptor<KakaoCodeRequest> request = ArgumentCaptor.forClass(KakaoCodeRequest.class);
        verify(kakaoOAuthService).issueTicket(request.capture());
        assertThat(request.getValue().code()).isEqualTo("kakao-code");
    }

    @Test
    void 카카오_인가_코드나_주소가_비어_있으면_400() throws Exception {
        mockMvc.perform(post("/api/auth/oauth/kakao/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"code\": \"\", \"redirectUri\": \"http://localhost:5173/oauth/kakao/callback\" }"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/auth/oauth/kakao/code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"code\": \"kakao-code\" }"))
                .andExpect(status().isBadRequest());
        verify(kakaoOAuthService, never()).issueTicket(any());
    }

    @Test
    void 카카오_표로_로그인하면_구글과_같은_엔드포인트에서_처리한다() throws Exception {
        TokenResponse token = TokenResponse.of("access", Duration.ofMinutes(30));
        when(oAuthLoginService.login(eq("kakao"), any())).thenReturn(new AuthResult<>(
                new LoginResponse(token, new LoginResponse.MemberInfo(3L, "kakao_3f9a0c1b7e2d", "runner@kakao.com", false)),
                "refresh"
        ));

        mockMvc.perform(post("/api/auth/oauth/kakao")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"token\": \"ticket\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.member.loginId").value("kakao_3f9a0c1b7e2d"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("refresh_token=refresh")));
    }

    @Test
    void 재발급은_로그인_없이_refresh_token_쿠키로_호출하고_새_쿠키를_받는다() throws Exception {
        when(authService.refresh("old-refresh")).thenReturn(
                new AuthResult<>(TokenResponse.of("new-access", Duration.ofMinutes(30)), "new-refresh")
        );

        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie(RefreshTokenCookie.NAME, "old-refresh")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("new-access"))
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token=new-refresh"),
                        containsString("HttpOnly")
                )));
    }

    @Test
    void refresh_token_쿠키_없이_재발급하면_401() throws Exception {
        when(authService.refresh(isNull())).thenThrow(new UnauthorizedException("로그인이 만료되었습니다. 다시 로그인해 주세요."));

        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void access_token_으로_로그아웃하면_204_이고_refresh_token_과_쿠키를_지운다() throws Exception {
        String accessToken = jwtProvider.createAccessToken(7L);

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token="),
                        containsString("Path=/api/auth"),
                        containsString("Max-Age=0")
                )));
        verify(authService).logout(7L);
    }

    @Test
    void 토큰_없이_로그아웃하면_401_JSON() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("Unauthorized"));
        verify(authService, never()).logout(anyLong());
    }

    @Test
    void refresh_token_이나_위조된_토큰을_Bearer_로_보내면_401() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createRefreshToken(7L)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        verify(authService, never()).logout(anyLong());
    }
}
