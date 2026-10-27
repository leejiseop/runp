package com.runb.api.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    // 서버 시각을 주입받아 쓰면 테스트에서 고정 시각(Clock.fixed)으로 바꿔 시간 경계를 확인할 수 있다.
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
