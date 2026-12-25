package com.neumarket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NeuMarketplaceApplication {

	public static void main(String[] args) {
		SpringApplication.run(NeuMarketplaceApplication.class, args);
	}

}
