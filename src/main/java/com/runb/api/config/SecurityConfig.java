package com.runb.api.config;

import com.runb.api.global.security.JwtAuthenticationFilter;
import com.runb.api.global.security.JwtProvider;
import com.runb.api.response.StatusCode;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider) throws Exception {
        http
                // 토큰 기반 API 라 세션·CSRF·기본 로그인 화면을 쓰지 않는다.
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // WebConfig 의 corsConfigurationSource 를 사용한다.
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        // 인증 없이 호출할 수 있는 API 허용 목록. 나머지는 모두 인증이 필요하다.
                        .requestMatchers(HttpMethod.POST, "/api/members").permitAll()
                        // 회원가입 이메일 인증 (가입 전에 쓰는 화면)
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup-email/code", "/api/auth/signup-email/verify").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/reviews").permitAll()
                        // 로그인, 소셜 로그인(/api/auth/oauth/google 등), 게스트 로그인, access token 재발급 (로그아웃은 access token 이 필요하다)
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/oauth/*", "/api/auth/oauth/kakao/code", "/api/auth/guest", "/api/auth/refresh").permitAll()
                        // 아이디 찾기 · 비밀번호 찾기 (로그인 전에 쓰는 화면, 본인 확인은 이메일 인증번호)
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/find-login-id/code", "/api/auth/find-login-id",
                                "/api/auth/password-reset/code", "/api/auth/password-reset/verify", "/api/auth/password-reset"
                        ).permitAll()
                        .requestMatchers("/error").permitAll()

                        // 코스 목록(GET /api/courses)·코스 상세(GET /api/courses/{courseId})는 로그인 없이 조회 가능
                        // /* 는 한 단계까지만 열림 → /api/courses/12 는 열리고, /api/courses/12/likes(좋아요)는 계속 로그인 필요
                        .requestMatchers(HttpMethod.GET, "/api/courses", "/api/courses/*").permitAll()
                        // 자치구 목록(GET /api/locations)은 로그인 없이 조회 가능 (코스·모임 목록의 자치구 드롭다운용)
                        .requestMatchers(HttpMethod.GET, "/api/locations").permitAll()
                        // 태그 목록(GET /api/tags)은 로그인 없이 조회 가능 (코스 상세·코스 등록·후기 작성의 태그 선택용)
                        // 태그 생성(POST /api/tags)은 계속 로그인 필요
                        .requestMatchers(HttpMethod.GET, "/api/tags").permitAll()
                        // 공지 목록·상세는 로그인 없이 조회 가능
                        .requestMatchers(HttpMethod.GET, "/api/notices", "/api/notices/*").permitAll()
                        // 약관 상세(GET /api/terms/{termsType})는 회원가입 화면에서도 보여줘야 해서 로그인 없이 조회 가능
                        .requestMatchers(HttpMethod.GET, "/api/terms/*").permitAll()
                        // 모임 목록(GET /api/crews/crewsList)은 로그인 없이 조회 가능 (코스 상세의 "이 코스에서 모집중")
                        // 비로그인이면 memberId 가 null -> 차단한 참가자 여부(hasBlockedParticipant)는 false
                        // 모임 참가·만들기는 계속 로그인 필요
                        .requestMatchers(HttpMethod.GET, "/api/crews/crewsList").permitAll()

                        .anyRequest().authenticated()
                )
                // Authorization: Bearer {access token} 을 검증해 로그인 회원을 SecurityContext 에 넣는다.
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class)
                // 기본값은 빈 본문의 403 이라, 다른 API 오류와 같은 JSON 모양으로 401/403 을 내려준다.
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, e) -> writeError(response, StatusCode.UNAUTHORIZED))
                        .accessDeniedHandler((request, response, e) -> writeError(response, StatusCode.FORBIDDEN))
                );
        return http.build();
    }

    // 비밀번호는 BCrypt(솔트 포함 단방향 해시)로 저장한다.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 필터 단계 오류는 GlobalExceptionHandler 를 거치지 않으므로 StatusResponse 와 같은 모양을 직접 쓴다.
    private static void writeError(HttpServletResponse response, StatusCode statusCode) throws IOException {
        int code = statusCode.getStatus().value();
        response.setStatus(code);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":" + code + ",\"message\":\"" + statusCode.getMessage() + "\"}");
    }

}
