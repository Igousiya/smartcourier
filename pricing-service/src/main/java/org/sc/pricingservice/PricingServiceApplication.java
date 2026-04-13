package org.sc.pricingservice;

import org.sc.common.logging.LoggingBootstrap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
@EnableKafka
@EnableCaching
public class PricingServiceApplication {

    public static void main(String[] args) {
        LoggingBootstrap.configureFileTargetEarly("pricing-service");
        SpringApplication.run(PricingServiceApplication.class, args);
    }
}
