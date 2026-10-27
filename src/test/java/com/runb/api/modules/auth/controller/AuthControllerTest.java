package com.runb.api.modules.auth.controller;

import com.runb.api.config.SecurityConfig;
import com.runb.api.exception.UnauthorizedException;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.dto.TokenResponse;
import com.runb.api.modules.auth.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtProvider.class})
@TestPropertySource(properties = "jwt.secret=test-secret-for-auth-controller-0123456789")
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @MockitoBean
    private AuthService authService;

    private static final String LOGIN_BODY = """
            { "loginId": "runner01", "password": "runP@1234" }
            """;

    @Test
    void 아이디와_비밀번호로_로그인하면_200과_토큰을_돌려준다() throws Exception {
        TokenResponse token = TokenResponse.of("access", Duration.ofMinutes(30), "refresh", Duration.ofDays(14));
        when(authService.login(any())).thenReturn(
                new LoginResponse(token, new LoginResponse.MemberInfo(1L, "runner01", "runner@runp.kr"))
        );

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.token.accessToken").value("access"))
                .andExpect(jsonPath("$.data.token.accessTokenExpiresIn").value(1800))
                .andExpect(jsonPath("$.data.member.loginId").value("runner01"))
                .andExpect(jsonPath("$.data.member.password").doesNotExist());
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
    void 로그인에_실패하면_401과_메시지를_돌려준다() throws Exception {
        when(authService.login(any())).thenThrow(new UnauthorizedException("아이디 또는 비밀번호가 올바르지 않습니다."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 올바르지 않습니다."));
    }

    @Test
    void 재발급은_로그인_없이_호출할_수_있다() throws Exception {
        when(authService.refresh(any())).thenReturn(
                TokenResponse.of("new-access", Duration.ofMinutes(30), "new-refresh", Duration.ofDays(14))
        );

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"refreshToken\": \"old-refresh\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value("new-access"))
                .andExpect(jsonPath("$.data.refreshToken").value("new-refresh"));
    }

    @Test
    void access_token_으로_로그아웃하면_204_이고_그_회원의_refresh_token_을_지운다() throws Exception {
        String accessToken = jwtProvider.createAccessToken(7L);

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNoContent());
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
