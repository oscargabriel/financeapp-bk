package com.oscargabriel.financeapp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FinanceappBkApplication {

	public static void main(String[] args) {
		SpringApplication.run(FinanceappBkApplication.class, args);
	}

}
