package com.runb.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
class ApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
