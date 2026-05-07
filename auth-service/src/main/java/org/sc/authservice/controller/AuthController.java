package org.sc.authservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sc.authservice.dto.AuthApiBodies;
import org.sc.authservice.dto.AuthDtos.AuthResponse;
import org.sc.authservice.dto.AuthDtos.ChangePasswordRequest;
import org.sc.authservice.dto.AuthDtos.CurrentUserResponse;
import org.sc.authservice.dto.AuthDtos.LoginRequest;
import org.sc.authservice.dto.AuthDtos.RegisterRequest;
import org.sc.authservice.dto.AuthDtos.RegisterResponse;
import org.sc.authservice.dto.AuthDtos.UpdateProfileRequest;
import org.sc.authservice.observability.TraceSupport;
import org.sc.authservice.service.AuthService;
import org.sc.common.api.ApiSuccessMetadata;
import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Validated
@Slf4j
@Tag(name = "Authentication", description = "APIs for user authentication and authorization")
public class AuthController {

    private final AuthService authService;
    private final TraceSupport traceSupport;

    @PostMapping("/register")
    @Operation(summary = "Register a new user", description = "Creates the account. Response has no tokens — call login next.")
    @ApiSuccessMetadata(code = "AUTH_REGISTER_SUCCESS", message = "User registered successfully")
    public ResponseEntity<AuthApiBodies.RegisterSuccessData> register(@Valid @RequestBody RegisterRequest request) {
        log.info("HTTP POST /api/v1/auth/register traceId={}", traceSupport.currentTraceId());
        RegisterResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(AuthApiBodies.fromRegisterResponse(response));
    }

    @PostMapping("/login")
    @Operation(summary = "Login", description = "Returns access and refresh JWTs for valid credentials.")
    @ApiSuccessMetadata(code = "AUTH_LOGIN_SUCCESS", message = "Login successful")
    public ResponseEntity<AuthApiBodies.TokenSuccessData> login(@Valid @RequestBody LoginRequest request) {
        log.info("HTTP POST /api/v1/auth/login traceId={}", traceSupport.currentTraceId());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(AuthApiBodies.fromAuthResponse(response));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh access token", description = "Query parameter `refreshToken` is required (JWT refresh string).")
    @ApiSuccessMetadata(code = "AUTH_REFRESH_SUCCESS", message = "Token refreshed successfully")
    public ResponseEntity<AuthApiBodies.TokenSuccessData> refresh(
            @Parameter(description = "Refresh token JWT from login", required = true) @RequestParam String refreshToken) {
        log.info("HTTP POST /api/v1/auth/refresh traceId={}", traceSupport.currentTraceId());
        AuthResponse response = authService.refresh(refreshToken);
        return ResponseEntity.ok(AuthApiBodies.fromAuthResponse(response));
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout", description = "Optional server-side refresh invalidation when `refreshToken` is sent.")
    @ApiSuccessMetadata(code = "AUTH_LOGOUT_SUCCESS", message = "You have been logged out successfully.")
    public ResponseEntity<AuthApiBodies.LogoutAck> logout(
            @Parameter(description = "Optional refresh token to revoke") @RequestParam(required = false) String refreshToken) {
        log.info("HTTP POST /api/v1/auth/logout traceId={}", traceSupport.currentTraceId());
        authService.logout(refreshToken);
        return ResponseEntity.ok(new AuthApiBodies.LogoutAck());
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(
            summary = "List users (admin)",
            description = "Requires role **ADMIN** (`ROLE_ADMIN` in JWT). Paginated; `sort` max 64 characters.")
    @ApiSuccessMetadata(code = "AUTH_USERS_LISTED", message = "Users retrieved successfully.")
    public ResponseEntity<AuthApiBodies.UsersListData> getUsers(
            @Parameter(description = "Zero-based page") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1–100") @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort spec, e.g. createdAt,desc") @RequestParam(defaultValue = "createdAt,desc") @Size(max = 64) String sort) {
        log.info("HTTP GET /api/v1/auth/users page={} size={} traceId={}", page, size, traceSupport.currentTraceId());
        return ResponseEntity.ok(new AuthApiBodies.UsersListData(authService.getUsers(page, size, sort)));
    }

    @GetMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get my profile", description = "User id comes from JWT subject only.")
    @ApiSuccessMetadata(code = "AUTH_PROFILE_RETRIEVED", message = "Profile retrieved successfully.")
    public ResponseEntity<AuthApiBodies.ProfileData> getProfile() {
        UUID userId = currentUserId();
        log.info("HTTP GET /api/v1/auth/profile userId={} traceId={}", userId, traceSupport.currentTraceId());
        CurrentUserResponse body = authService.getCurrentUser(userId);
        return ResponseEntity.ok(AuthApiBodies.fromCurrentUser(body));
    }

    @PutMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update my profile", description = "Same user as JWT; password changes use change-password.")
    @ApiSuccessMetadata(code = "AUTH_PROFILE_UPDATED", message = "Your profile details were updated successfully.")
    public ResponseEntity<AuthApiBodies.ProfileData> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        UUID userId = currentUserId();
        log.info("HTTP PUT /api/v1/auth/profile userId={} traceId={}", userId, traceSupport.currentTraceId());
        CurrentUserResponse body = authService.updateProfile(userId, request);
        return ResponseEntity.ok(AuthApiBodies.fromCurrentUser(body));
    }

    @PostMapping("/change-password")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Change password", description = "Requires current password and a new password meeting strength rules.")
    @ApiSuccessMetadata(code = "AUTH_PASSWORD_CHANGED", message = "Password changed successfully")
    public ResponseEntity<AuthApiBodies.PasswordChangeAck> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = currentUserId();
        log.info("HTTP POST /api/v1/auth/change-password userId={} traceId={}", userId, traceSupport.currentTraceId());
        authService.changePassword(userId, request);
        return ResponseEntity.ok(new AuthApiBodies.PasswordChangeAck());
    }

    private UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof String principal)) {
            throw new ServiceException("Not authenticated", HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        }
        try {
            return UUID.fromString(principal);
        } catch (IllegalArgumentException e) {
            throw new ServiceException("Invalid security principal", HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        }
    }
}
