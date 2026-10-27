package com.runb.api.global.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 요청마다 Authorization: Bearer {access token} 을 검증해서 로그인한 회원 id 를 SecurityContext 에 넣는다.
 * 컨트롤러에서는 @AuthenticationPrincipal Long memberId 로 꺼내 쓴다.
 *
 * 토큰이 없거나 잘못됐으면 아무것도 넣지 않고 넘긴다.
 * → 인증이 필요한 API 면 SecurityConfig 의 authenticationEntryPoint 가 401 로 응답한다.
 *
 * @Component 로 등록하면 Spring Boot 가 서블릿 필터로도 한 번 더 등록하므로, SecurityConfig 에서 직접 만든다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            try {
                Long memberId = jwtProvider.parseAccessToken(header.substring(BEARER_PREFIX.length()));

                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(memberId, null, List.of()));
                SecurityContextHolder.setContext(context);
            } catch (JwtException e) {
                // 만료·위조된 토큰. 토큰 값은 로그에 남기지 않는다.
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
