package com.runb.api.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * 요청 메서드·경로를 MDC 에 넣어서, 그 요청을 처리하다 남긴 로그가 어느 API 에서 났는지 알 수 있게 한다.
 * DiscordWebhookAppender 가 이 값을 알림의 "요청" 칸으로 보여준다. (예: GET /api/courses?page=-1)
 *
 * Security 필터보다 먼저 돌아야 인증 단계에서 남긴 로그에도 붙으므로 가장 앞 순서로 둔다.
 * 본문·헤더는 넣지 않는다 (비밀번호·토큰이 로그에 남지 않게).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogContextFilter extends OncePerRequestFilter {

    public static final String REQUEST_KEY = "request";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        MDC.put(REQUEST_KEY, request.getMethod() + " " + request.getRequestURI() + query(request));
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(REQUEST_KEY);
        }
    }

    // 한글 검색어가 %EA%B3%A0... 로 보이지 않게 풀어서 넣는다. 잘못 인코딩된 값이면 그대로 둔다
    private static String query(HttpServletRequest request) {
        String query = request.getQueryString();
        if (query == null) {
            return "";
        }
        try {
            return "?" + URLDecoder.decode(query, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "?" + query;
        }
    }
}
