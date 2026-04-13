package org.sc.shipmentservice;

import org.sc.common.logging.LoggingBootstrap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class ShipmentServiceApplication {
    public static void main(String[] args) {
        LoggingBootstrap.configureFileTargetEarly("shipment-service");
        SpringApplication.run(ShipmentServiceApplication.class, args);
    }
}
