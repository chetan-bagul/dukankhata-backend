package com.dukanKhataBackend.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class DemoApplication {

	public static void main(String[] args) {
		// PostgreSQL may reject the legacy zone ID that Java picks up from Windows.
		if ("Asia/Calcutta".equals(TimeZone.getDefault().getID())) {
			TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
		}
		SpringApplication app = new SpringApplication(DemoApplication.class);
        app.addInitializers(context ->
            com.dukanKhataBackend.demo.config.LaunchPolicy.validate(context.getEnvironment()));
        app.run(args);
	}


}
