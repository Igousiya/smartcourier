package org.sc.authservice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.sc.authservice.validation.AuthValidationPatterns;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Set;

public class AuthDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginRequest {
        @NotBlank
        @Size(max = 254)
        @Pattern(regexp = AuthValidationPatterns.EMAIL, message = AuthValidationPatterns.EMAIL_MESSAGE)
        @Schema(description = "Account email", example = "user@example.com")
        private String email;
        @NotBlank
        @Size(max = 128)
        @Schema(description = "Account password", example = "yourPassword")
        private String password;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisterRequest {
        @NotBlank
        @Size(max = 254)
        @Pattern(regexp = AuthValidationPatterns.EMAIL, message = AuthValidationPatterns.EMAIL_MESSAGE)
        @Schema(example = "user@example.com")
        private String email;
        @NotBlank
        @Size(min = 8, max = 128)
        @Pattern(regexp = AuthValidationPatterns.PASSWORD, message = AuthValidationPatterns.PASSWORD_MESSAGE)
        @Schema(
                description = "8–128 chars, upper, lower, digit, special",
                example = "SecretPass1!")
        private String password;
        @NotBlank
        @Size(max = 100)
        @Schema(example = "Jane Doe")
        private String fullName;
        @Pattern(regexp = AuthValidationPatterns.PHONE_OPTIONAL, message = AuthValidationPatterns.PHONE_INTERNATIONAL_MESSAGE)
        @Schema(example = "+919876543210")
        private String phone;
        private Set<String> roles;
    }

    /**
     * Successful registration — no tokens; clients must call {@code POST /login} (or refresh after login) to obtain JWTs.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisterResponse {
        private String message;
        private String userId;
        private String email;
        private Set<String> roles;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuthResponse {
        private String message;
        private String accessToken;
        private String refreshToken;
        private String tokenType;
        private Long expiresIn;
        private String userId;
        private String email;
        private Set<String> roles;

        @Data
        @Builder
        @NoArgsConstructor
        @AllArgsConstructor
        public static class UserDto {
            private String userId;
            private String email;
            private String fullName;
            private boolean enabled;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsersListResponse {
        private String message;
        private List<AuthResponse.UserDto> users;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CurrentUserResponse {
        /** Present on successful GET/PUT profile responses. */
        private String message;
        private String userId;
        private String email;
        private String fullName;
        private String phone;
        private boolean enabled;
        private Set<String> roles;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateProfileRequest {
        /**
         * Profile fields only — never password (use POST /api/v1/auth/change-password). Omit a field to leave it unchanged.
         * Send {@code "phone": ""} to clear phone.
         */
        @Size(max = 254)
        @Pattern(regexp = AuthValidationPatterns.EMAIL_OPTIONAL, message = AuthValidationPatterns.EMAIL_MESSAGE)
        @Schema(example = "user@example.com")
        private String email;
        @Size(max = 100)
        @Schema(example = "Jane Doe")
        private String fullName;
        @Pattern(regexp = AuthValidationPatterns.PHONE_OPTIONAL, message = AuthValidationPatterns.PHONE_INTERNATIONAL_MESSAGE)
        @Schema(example = "+919876543210")
        private String phone;

        @AssertTrue(message = "Provide at least one field to update: email, fullName, or phone (use empty string for phone to clear)")
        public boolean isValidUpdatePayload() {
            boolean hasEmail = email != null && !email.isBlank();
            boolean hasName = fullName != null && !fullName.isBlank();
            boolean touchesPhone = phone != null;
            return hasEmail || hasName || touchesPhone;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangePasswordRequest {
        @NotBlank
        @Size(max = 128)
        @Schema(example = "OldSecret1!")
        private String currentPassword;
        @NotBlank
        @Size(min = 8, max = 128)
        @Pattern(regexp = AuthValidationPatterns.PASSWORD, message = AuthValidationPatterns.PASSWORD_MESSAGE)
        @Schema(example = "NewSecret1!")
        private String newPassword;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PasswordChangeResponse {
        private String message;
        private String code;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LogoutResponse {
        private String message;
    }
}
