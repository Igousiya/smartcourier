package org.sc.gateway.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Ensures the gateway exposes a valid OpenAPI 3 document at {@code /v3/api-docs} (required by Swagger UI).
 * Microservice specs are loaded via the UI definition dropdown ({@code /v3/api-docs/auth}, etc.).
 */
@Configuration
public class GatewayOpenApiConfig {

    @Bean
    public OpenAPI gatewayOpenApi() {
        return new OpenAPI()
                .openapi("3.0.1")
                .info(new Info()
                        .title("SmartCourier API Gateway")
                        .version("1.0")
                        .description("""
                                Aggregated entry point for all microservices. In Swagger UI, open the **definition** \
                                dropdown and pick **Auth**, **Order**, **Shipment**, **Pricing**, or **Notification**.

                                Call APIs on the same host/port as this UI (e.g. `http://localhost:8080` locally or \
                                through Docker port mapping). Use **Authorize** with a JWT for protected routes.
                                """));
    }
}
