package org.sc.shipmentservice.config;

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
                        .title("Shipment Service API")
                        .version("v1")
                        .description("""
                                **Service:** `shipment-service` — shipments, courier registry, and courier workflow.

                                **Security:** Bearer JWT. **ADMIN** for `GET /shipments` (search). **ADMIN** or **COURIER** for `GET /shipments/assigned`, `GET /shipments/{id}` (courier: own assignments only). **COURIER** for workflow `POST /shipments/{id}/*` and `GET /shipments/my/history`.

                                **Shipment lifecycle (domain model):** CREATED → ASSIGNED → ACCEPTED → PICKED_UP → IN_TRANSIT → DELIVERED (with CANCELLED/FAILED as terminals). Courier actions advance state when rules allow; `POST /{id}/back` moves one step back where supported.

                                **Query params:** `GET /shipments` uses `page` ≥ 0, `size` 1–100; optional filters: `status`, `courierId`, `orderId`, `shipmentId`, `createdAfter`/`createdBefore`, `assignedAfter`/`assignedBefore` (ISO-8601 datetimes).

                                **Couriers:** `GET /api/v1/couriers` (**ADMIN**). `GET /api/v1/couriers/me` requires **COURIER** and a courier row linked to the JWT user.
                                """))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
