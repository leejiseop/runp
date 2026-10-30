package com.runb.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// 로그인은 JWT 필터(SecurityConfig)로만 한다. 기본 사용자(user / 임시 비밀번호)를 만드는 자동 설정은 쓰지 않으므로 뺀다
// (빼지 않으면 기동할 때마다 "Using generated security password" WARN 이 남고 Discord WARN 채널로도 간다)
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class ApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(ApiApplication.class, args);
	}

}
