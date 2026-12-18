package com.dukanKhataBackend.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.TimeZone;

@SpringBootApplication
@RestController
public class DemoApplication {

	public static void main(String[] args) {
		// PostgreSQL may reject the legacy zone ID that Java picks up from Windows.
		if ("Asia/Calcutta".equals(TimeZone.getDefault().getID())) {
			TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
		}
		SpringApplication.run(DemoApplication.class, args);
	}
	@RequestMapping("/")
	String abc(){
		return("hello Chetan");
	}


}
