package org.sc.authservice.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlywayConfig {

    /**
     * Runs {@code repair} before {@code migrate} so edited-but-already-applied scripts (checksum drift)
     * do not block startup. Disable in environments where migration files must never be reconciled
     * automatically: {@code sc.flyway.repair-before-migrate=false}.
     */
    @Bean
    @ConditionalOnProperty(prefix = "sc.flyway", name = "repair-before-migrate", havingValue = "true",
            matchIfMissing = true)
    FlywayMigrationStrategy flywayRepairThenMigrate() {
        return flyway -> {
            flyway.repair();
            flyway.migrate();
        };
    }
}
