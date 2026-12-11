package com.payguard;

import org.springframework.boot.SpringApplication;

public class TestPayguardApplication {

	public static void main(String[] args) {
		SpringApplication.from(PayguardApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
