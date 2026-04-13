package org.sc.authservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI api() {
        // Do not add a global SecurityRequirement — it marks login/register as JWT-only in Swagger UI.
        // Use @SecurityRequirement on protected operations in controllers instead.
        return new OpenAPI()
                .openapi("3.0.1")
                .info(new Info()
                        .title("Auth Service API")
                        .version("v1")
                        .description("""
                            ## 🔐 Auth Service

                            Handles **authentication, authorization, JWT token management, and user profile operations**.

                            ---
                            
                            ## 📌 Authentication Flow

                            1. **Register** → Create a new user account  
                            2. **Login** → Receive Access Token + Refresh Token  
                            3. **Use Access Token** → Call protected APIs  
                            4. **Refresh Token** → Get new access token when expired  
                            5. **Logout** → Invalidate refresh token (optional)

                            ---
                            
                            ## 🔑 Authentication

                            Protected APIs require a **Bearer JWT token**.

                            ```
                            Authorization: Bearer <access_token>
                            ```

                            ---
                            
                            ## 📂 API Endpoints

                            ### 🟢 Public APIs
                            - **POST `/api/v1/auth/register`**  
                              Register a new user account.

                            - **POST `/api/v1/auth/login`**  
                              Authenticate user and return access + refresh tokens.

                            - **POST `/api/v1/auth/refresh`**  
                              Generate new access token using refresh token.

                            - **POST `/api/v1/auth/logout`**  
                              Logout user and optionally invalidate refresh token.

                            ---
                            
                            ### 🔒 Protected APIs

                            - **GET `/api/v1/auth/users`**  
                              Retrieve paginated list of users (**ADMIN only**).

                            - **GET `/api/v1/auth/profile`**  
                              Get current authenticated user profile.

                            - **PUT `/api/v1/auth/profile`**  
                              Update current user profile details.

                            - **POST `/api/v1/auth/change-password`**  
                              Change password for authenticated user.

                            ---
                            
                            ## 🧾 Validation Rules

                            - **Email**
                              - Required
                              - Max length: 254 characters
                              - Must follow valid email format

                            - **Password**
                              - Length: 8–128 characters
                              - Must include:
                                - Uppercase letter
                                - Lowercase letter
                                - Number
                                - Special character

                            - **Full Name**
                              - Max length: 100 characters

                            - **Phone (Optional)**
                              - Must follow international (E.164) format

                            - **Pagination**
                              - `page` ≥ 0
                              - `size` between 1–100
                              - `sort` max 64 characters (e.g. `createdAt,desc`)

                            ---
                            
                            ## ⚠️ Error Handling

                            APIs return standard HTTP status codes:

                            - **400** → Validation error / bad request  
                            - **401** → Unauthorized (invalid/missing token)  
                            - **403** → Forbidden (insufficient permissions)  
                            - **404** → Resource not found  
                            - **500** → Internal server error  

                            ---
                            
                            ## 📊 Notes

                            - User identity is derived from **JWT subject**  
                            - Password updates are handled only via `/change-password`  
                            - Refresh tokens should be stored securely and never exposed  

                            ---
                            
                            ## 🧪 Example Usage

                            1. Register → Login → Copy token  
                            2. Click **Authorize** in Swagger  
                            3. Paste: `Bearer <token>`  
                            4. Access protected APIs  

                            ---
                            
                            """))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
