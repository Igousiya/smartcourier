package org.sc.gateway;

import org.sc.common.logging.LoggingBootstrap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        LoggingBootstrap.configureFileTargetEarly("api-gateway");
        SpringApplication.run(GatewayApplication.class, args);
    }

}
