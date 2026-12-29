package com.runb.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class OrsConfig {

    // ORS(OpenRouteService) 호출용 HTTP 클라이언트 (OrsClient 에서 사용).
    // 프론트 axios 타임아웃(10초)보다 먼저 끝나도록 연결 + 응답 대기를 합쳐 8초 안으로 둔다.
    @Bean
    public RestClient orsRestClient(
            @Value("${ors.base-url}") String baseUrl,
            @Value("${ors.connect-timeout}") Duration connectTimeout,
            @Value("${ors.read-timeout}") Duration readTimeout
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

}
