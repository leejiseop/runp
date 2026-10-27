package com.runb.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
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
                        .requestMatchers("/error").permitAll()

                        // 코스 목록(GET /api/courses)·코스 상세(GET /api/courses/{courseId})는 로그인 없이 조회 가능
                        // /* 는 한 단계까지만 열림 → /api/courses/12 는 열리고, /api/courses/12/likes(좋아요)는 계속 로그인 필요
                        .requestMatchers(HttpMethod.GET, "/api/courses", "/api/courses/*").permitAll()
                        // 자치구 목록(GET /api/locations)은 로그인 없이 조회 가능 (코스·모임 목록의 자치구 드롭다운용)
                        .requestMatchers(HttpMethod.GET, "/api/locations").permitAll()

                        .anyRequest().authenticated()
                );
        return http.build();
    }

    // 비밀번호는 BCrypt(솔트 포함 단방향 해시)로 저장한다.
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

}
