package org.sc.notificationservice;

import org.sc.common.logging.LoggingBootstrap;
import org.sc.notificationservice.config.NotificationRelayProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@EnableConfigurationProperties(NotificationRelayProperties.class)
public class NotificationServiceApplication {

    public static void main(String[] args) {
        LoggingBootstrap.configureFileTargetEarly("notification-service");
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

}
