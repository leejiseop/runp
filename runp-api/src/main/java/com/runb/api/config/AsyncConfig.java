package com.runb.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// @Async 작업(예: 인증번호 메일 발송 EmailSender)을 켠다. Spring Boot 가 만든 applicationTaskExecutor 스레드에서 돈다.
@Configuration
@EnableAsync
public class AsyncConfig {
}
