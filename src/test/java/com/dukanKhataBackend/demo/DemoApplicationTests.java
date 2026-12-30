package com.dukanKhataBackend.demo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="RUN_BACKEND_INTEGRATION", matches="true")
@org.springframework.test.context.TestPropertySource(locations="classpath:isolated.properties")
@SpringBootTest
class DemoApplicationTests {

	@Test
	void contextLoads() {
	}

}
