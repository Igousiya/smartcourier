package org.sc.pricingservice.config;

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
                        .title("Pricing Service API")
                        .version("v1")
                        .description("""
                                **Service:** `pricing-service` — tariff CRUD (admin), order pricing lookup, **public** route quotes, and **authenticated** quotes with persisted sender/receiver.

                                **Security:** Bearer JWT on admin, order-pricing, and **`POST /api/v1/pricing/calculate`**. **`GET /api/v1/pricing/calculate`** is **public** (no JWT); rate-limited per IP; Redis-cached by PIN pair and weight.

                                **Money:** Fee fields are **minor units** (e.g. cents/paise), non-negative **Long** (`@Min(0)`).

                                **Endpoints**
                                - `GET /api/v1/pricing/calculate?sourcePincode=&destinationPincode=&weightKg=` — public route quote (Indian PINs, weight kg, distance + weight + fare).
                                - `POST /api/v1/pricing/calculate` — **Bearer JWT**; JSON body with `sender` / `receiver` each `name`, `phone`, `address`, `pincode`, plus `weightKg`; returns `quoteId` + `pricing`; row stored in `route_pricing_quote`.
                                - `GET /api/v1/pricing/tariffs` — list tariffs (**ADMIN**).
                                - `GET /api/v1/pricing/tariffs/{id}` — tariff by id (**ADMIN**).
                                - `POST /api/v1/pricing/tariffs` — create tariff (**ADMIN**); optional `currency` max **8** chars; `effectiveFrom` defaults to now if omitted.
                                - `GET /api/v1/pricing/orders/{orderId}` — pricing snapshot / quote for that order.
                                """))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
