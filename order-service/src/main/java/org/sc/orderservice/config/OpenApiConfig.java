package org.sc.orderservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI api() {
        return new OpenAPI()
                .openapi("3.0.1")
                .info(new Info()
                        .title("Order Service API")
                        .version("v1")
                        .description("""
                                **Service:** `order-service` — customer orders, pricing wait, confirm/cancel, read-only status.

                                **Security:** All operations require a **Bearer JWT** (see gateway / auth-service).

                                **Endpoints**
                                - `POST /api/v1/orders` — create order for the authenticated customer; waits for pricing event (bounded).
                                - `GET /api/v1/orders/me` — **customer** list of own orders; optional `status`; pagination (`page`, `size`, `sort`).
                                - `GET /api/v1/orders` — **ADMIN** list; optional `status`, `userId` (customer id); same pagination.
                                - `GET /api/v1/orders/{id}/status` — current status only (customer: own orders; admin: any).
                                - `GET /api/v1/orders/{id}` — full order by id if accessible to caller.
                                - `PATCH /api/v1/orders/{id}/confirm` — customer confirms priced order.
                                - `POST /api/v1/orders/{id}/cancel` — cancel when allowed.

                                **Request constraints (create)** — see `OrderRequest` schema: addresses not blank; **6-digit Indian PIN** pickup/dropoff pincodes (`^[1-9][0-9]{5}$`); **weightKg** positive, up to **9999.99** kg (`NUMERIC(6,2)`).
                                """))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
