package org.sc.notificationservice.config;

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
                        .title("Notification Service API")
                        .version("v1")
                        .description("""
                                **Service:** `notification-service` — send notifications, list/read, look up by order, and email/SMS templates (admin).

                                **Security:** Bearer JWT. **ADMIN** or **SYSTEM** for send; authenticated users for list, order lookup, and read as per controller.

                                **Channel:** `EMAIL` or `SMS` (case-insensitive) on requests.

                                **Payload limits (validation):**
                                - `subject` / `subjectTemplate`: max **512** chars when present.
                                - `body` / `bodyTemplate`: max **8000** chars, required where marked `@NotBlank`.
                                - Template `code`: max **64**; template `name`: max **255** (updates use `UpdateTemplateRequest`).

                                **Endpoints**
                                - `POST /api/v1/notifications/send` — enqueue/send (ADMIN or SYSTEM).
                                - `GET /api/v1/notifications` — paginated list (`page` ≥ 0, `size` 1–100); omit `userId` for your own notifications (admins: omit to list all).
                                - `GET /api/v1/notifications/{id}` — single notification by id (own rows for non-admins; **ADMIN** any row).
                                - `GET /api/v1/notifications/for-order/{orderId}` — paginated notifications for that **order**, newest first (own rows for customers; all rows for that order when **ADMIN**).
                                - `POST /api/v1/notifications/{orderId}` — latest notification for that **order** for the current user, or a fallback message.
                                - `POST /api/v1/notifications/{id}/read` — mark read (authenticated; `id` is notification id).
                                - `.../templates` — CRUD templates (**ADMIN** on controller class).
                                """))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
