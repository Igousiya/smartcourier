package org.sc.authservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.sc.authservice.jooq.tables.records.RefreshTokensRecord;
import org.sc.authservice.jooq.tables.records.UsersRecord;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.sc.common.error.ServiceException;
import org.sc.authservice.dto.AuthDtos.AuthResponse;
import org.sc.authservice.dto.AuthDtos.ChangePasswordRequest;
import org.sc.authservice.dto.AuthDtos.CurrentUserResponse;
import org.sc.authservice.dto.AuthDtos.LoginRequest;
import org.sc.authservice.dto.AuthDtos.RegisterRequest;
import org.sc.authservice.dto.AuthDtos.RegisterResponse;
import org.sc.authservice.dto.AuthDtos.UpdateProfileRequest;
import org.sc.authservice.dto.Events.UserCreatedEvent;
import org.sc.authservice.exception.AuthException;
import org.sc.authservice.security.JwtProperties;
import org.sc.authservice.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.sc.authservice.jooq.Tables.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

        private final DSLContext dsl;
        private final PasswordEncoder passwordEncoder;
        private final JwtService jwtService;
        private final JwtProperties jwtProperties;
        private final ObjectMapper objectMapper;

        @Transactional
        public RegisterResponse register(RegisterRequest request) {
                String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
                log.info("Register attempt email={}", normalizedEmail);
                boolean emailTaken =
                                dsl.fetchExists(USERS, DSL.lower(USERS.EMAIL).eq(normalizedEmail));
                String normalizedPhone =
                                request.getPhone() != null && !request.getPhone().isBlank()
                                                ? request.getPhone().trim()
                                                : null;
                boolean phoneTaken =
                                normalizedPhone != null
                                                && dsl.fetchExists(USERS, USERS.PHONE.eq(normalizedPhone));

                if (emailTaken && phoneTaken) {
                        log.warn(
                                        "Register rejected: email and phone already exist email={} phone={}",
                                        normalizedEmail,
                                        normalizedPhone);
                        throw new AuthException(
                                        "This email address and phone number are already registered. "
                                                        + "Sign in with an existing account, or use a different email and phone.",
                                        HttpStatus.CONFLICT,
                                        "EMAIL_AND_PHONE_EXIST",
                                        List.of("field=email", "field=phone"));
                }
                if (emailTaken) {
                        log.warn("Register rejected: email already exists email={}", normalizedEmail);
                        throw new AuthException(
                                        "This email address is already registered. Try signing in or use another email.",
                                        HttpStatus.CONFLICT,
                                        "USER_EXISTS",
                                        List.of("field=email"));
                }
                if (phoneTaken) {
                        log.warn("Register rejected: phone already exists phone={}", normalizedPhone);
                        throw new AuthException(
                                        "This phone number is already registered. Use a different number or sign in with your existing account.",
                                        HttpStatus.CONFLICT,
                                        "PHONE_EXISTS",
                                        List.of("field=phone"));
                }

                UUID userId = UUID.randomUUID();
                String encodedPassword = passwordEncoder.encode(request.getPassword());

                // 2. Insert User
                dsl.insertInto(USERS)
                                .set(USERS.ID, userId)
                                .set(USERS.EMAIL, normalizedEmail)
                                .set(USERS.PASSWORD_HASH, encodedPassword)
                                .set(USERS.FULL_NAME, request.getFullName().trim())
                                .set(USERS.PHONE, normalizedPhone)
                                .execute();

                // 3. Assign Roles (default to CUSTOMER if none provided)
                Set<String> roleCodes = (request.getRoles() == null || request.getRoles().isEmpty())
                                ? Set.of("CUSTOMER")
                                : request.getRoles();

                for (String roleCode : roleCodes) {
                        Integer roleId = dsl.select(ROLES.ID)
                                        .from(ROLES)
                                        .where(ROLES.CODE.eq(roleCode))
                                        .fetchOneInto(Integer.class);

                        if (roleId != null) {
                                dsl.insertInto(USER_ROLES)
                                                .set(USER_ROLES.USER_ID, userId)
                                                .set(USER_ROLES.ROLE_ID, roleId)
                                                .execute();
                        }
                }

                // 4. Create Outbox Event
                UserCreatedEvent event = UserCreatedEvent.builder()
                                .version("v1")
                                .eventId(UUID.randomUUID())
                                .eventType("user.created")
                                .occurredAt(Instant.now())
                                .userId(userId)
                                .email(normalizedEmail)
                                .fullName(request.getFullName().trim())
                                .phone(normalizedPhone)
                                .roles(roleCodes)
                                .build();

                saveToOutbox("user.created", event);

                Set<String> assignedRoles = roleCodesForUser(userId);
                log.info("User registered userId={} email={}", userId, normalizedEmail);
                return RegisterResponse.builder()
                                .userId(userId.toString())
                                .email(normalizedEmail)
                                .roles(assignedRoles)
                                .build();
        }

        private static final int MAX_FAILED_ATTEMPTS = 5;
        private static final long LOCK_TIME_DURATION_MINUTES = 15;

        @Transactional
        public AuthResponse login(LoginRequest request) {
                String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
                log.info("Login attempt email={}", normalizedEmail);
                UsersRecord user = dsl.selectFrom(USERS)
                                .where(DSL.lower(USERS.EMAIL).eq(normalizedEmail))
                                .fetchOne();

                if (user == null) {
                        log.warn("Login failed: unknown email email={}", normalizedEmail);
                        throw new AuthException("Invalid credentials", HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
                }

                if (!user.getEnabled()) {
                        log.warn("Login failed: account disabled userId={}", user.getId());
                        throw new AuthException("Account disabled", HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED");
                }

                // Check if account is locked
                if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(OffsetDateTime.now())) {
                        log.warn("Login failed: account locked userId={} until={}", user.getId(), user.getLockedUntil());
                        throw new AuthException("Account is locked until " + user.getLockedUntil(),
                                        HttpStatus.FORBIDDEN,
                                        "ACCOUNT_LOCKED");
                }

                if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
                        handleFailedLogin(user);
                        log.warn("Login failed: bad password userId={}", user.getId());
                        throw new AuthException("Invalid credentials", HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
                }

                // Reset failed attempts on success
                dsl.update(USERS)
                                .set(USERS.FAILED_LOGIN_ATTEMPTS, 0)
                                .set(USERS.LOCKED_UNTIL, (OffsetDateTime) null)
                                .where(USERS.ID.eq(user.getId()))
                                .execute();

                log.info("Login success userId={} email={}", user.getId(), user.getEmail());
                return loginWithUser(user);
        }

        private void handleFailedLogin(UsersRecord user) {
                int newAttempts = user.getFailedLoginAttempts() + 1;
                var update = dsl.update(USERS)
                                .set(USERS.FAILED_LOGIN_ATTEMPTS, newAttempts);

                if (newAttempts >= MAX_FAILED_ATTEMPTS) {
                        update.set(USERS.LOCKED_UNTIL, OffsetDateTime.now().plusMinutes(LOCK_TIME_DURATION_MINUTES));
                }

                update.where(USERS.ID.eq(user.getId())).execute();
        }

        public List<AuthResponse.UserDto> getUsers(int page, int size, String sort) {
                log.info("Admin list users page={} size={}", page, size);
                int safeSize = Math.min(Math.max(1, size), 100);
                SortField<?> orderBy = resolveUserSort(sort);
                return dsl.selectFrom(USERS)
                                .orderBy(orderBy)
                                .limit(safeSize)
                                .offset((long) page * safeSize)
                                .fetch()
                                .map(user -> AuthResponse.UserDto.builder()
                                                .userId(user.getId().toString())
                                                .email(user.getEmail())
                                                .fullName(user.getFullName())
                                                .enabled(user.getEnabled())
                                                .build());
        }

        private SortField<?> resolveUserSort(String sort) {
                String[] parts = sort.split(",");
                if (parts.length != 2) {
                        throw new ServiceException(
                                        "sort must be field,direction (e.g. createdAt,desc)",
                                        HttpStatus.BAD_REQUEST,
                                        "AUTH_VALIDATION");
                }
                String field = parts[0].trim();
                String dir = parts[1].trim();
                if (!dir.equalsIgnoreCase("asc") && !dir.equalsIgnoreCase("desc")) {
                        throw new ServiceException(
                                        "sort direction must be asc or desc",
                                        HttpStatus.BAD_REQUEST,
                                        "AUTH_VALIDATION");
                }
                boolean asc = dir.equalsIgnoreCase("asc");
                return switch (field.toLowerCase()) {
                        case "createdat" -> asc ? USERS.CREATED_AT.asc() : USERS.CREATED_AT.desc();
                        case "email" -> asc ? USERS.EMAIL.asc() : USERS.EMAIL.desc();
                        case "fullname" -> asc ? USERS.FULL_NAME.asc() : USERS.FULL_NAME.desc();
                        case "id" -> asc ? USERS.ID.asc() : USERS.ID.desc();
                        default -> throw new ServiceException(
                                        "Unsupported sort field: " + field
                                                        + ". Use createdAt, email, fullName, or id.",
                                        HttpStatus.BAD_REQUEST,
                                        "AUTH_VALIDATION");
                };
        }

        public CurrentUserResponse getCurrentUser(UUID userId) {
                log.info("Get current user userId={}", userId);
                UsersRecord user = dsl.selectFrom(USERS).where(USERS.ID.eq(userId)).fetchOne();
                if (user == null) {
                        throw new AuthException("User not found", HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
                }
                return CurrentUserResponse.builder()
                                .userId(user.getId().toString())
                                .email(user.getEmail())
                                .fullName(user.getFullName())
                                .phone(user.getPhone())
                                .enabled(user.getEnabled())
                                .roles(roleCodesForUser(userId))
                                .build();
        }

        @Transactional
        public CurrentUserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
                log.info("Profile update userId={}", userId);
                UsersRecord user = dsl.selectFrom(USERS).where(USERS.ID.eq(userId)).fetchOne();
                if (user == null) {
                        throw new AuthException("User not found", HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
                }

                boolean emailTouched = request.getEmail() != null && !request.getEmail().isBlank();
                boolean nameTouched = request.getFullName() != null && !request.getFullName().isBlank();
                boolean phoneTouched = request.getPhone() != null;

                String normalizedNewEmail = null;
                if (emailTouched) {
                        normalizedNewEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
                }
                String newNameTrimmed = null;
                if (nameTouched) {
                        newNameTrimmed = request.getFullName().trim();
                }
                String newPhoneValue = null;
                boolean clearingPhone = false;
                if (phoneTouched) {
                        if (request.getPhone().isBlank()) {
                                clearingPhone = true;
                                newPhoneValue = null;
                        } else {
                                newPhoneValue = request.getPhone().trim();
                        }
                }

                String currentEmailNorm =
                                user.getEmail() == null ? "" : user.getEmail().toLowerCase(Locale.ROOT);
                boolean emailChanged =
                                emailTouched && !normalizedNewEmail.equals(currentEmailNorm);

                String currentNameNorm =
                                user.getFullName() == null ? "" : user.getFullName().trim();
                boolean nameChanged = nameTouched && !newNameTrimmed.equals(currentNameNorm);

                boolean phoneChanged = false;
                if (phoneTouched) {
                        if (clearingPhone) {
                                phoneChanged = user.getPhone() != null;
                        } else {
                                phoneChanged = !Objects.equals(newPhoneValue, user.getPhone());
                        }
                }

                if (!emailChanged && !nameChanged && !phoneChanged) {
                        log.warn("Profile update rejected: no effective changes userId={}", userId);
                        throw new AuthException(
                                        "No changes were submitted. Your profile already has these details.",
                                        HttpStatus.BAD_REQUEST,
                                        "PROFILE_UNCHANGED");
                }

                boolean emailConflict = false;
                if (emailChanged && normalizedNewEmail != null) {
                        emailConflict =
                                        dsl.fetchExists(
                                                        USERS,
                                                        DSL.lower(USERS.EMAIL)
                                                                        .eq(normalizedNewEmail)
                                                                        .and(USERS.ID.ne(userId)));
                }

                boolean phoneConflict = false;
                if (phoneChanged && newPhoneValue != null) {
                        phoneConflict =
                                        dsl.fetchExists(
                                                        USERS,
                                                        USERS.PHONE.eq(newPhoneValue).and(USERS.ID.ne(userId)));
                }

                if (emailConflict && phoneConflict) {
                        log.warn(
                                        "Profile update rejected: email and phone in use by others userId={}",
                                        userId);
                        throw new AuthException(
                                        "The email and phone number you chose are each already used by another account. "
                                                        + "Please pick a different email, a different phone number, or both.",
                                        HttpStatus.CONFLICT,
                                        "EMAIL_AND_PHONE_EXIST",
                                        List.of("field=email", "field=phone"));
                }
                if (emailConflict) {
                        log.warn("Profile update rejected: email in use userId={}", userId);
                        throw new AuthException(
                                        "That email address is already in use by another account.",
                                        HttpStatus.CONFLICT,
                                        "EMAIL_EXISTS",
                                        List.of("field=email"));
                }
                if (phoneConflict) {
                        log.warn("Profile update rejected: phone in use userId={}", userId);
                        throw new AuthException(
                                        "That phone number is already in use by another account.",
                                        HttpStatus.CONFLICT,
                                        "PHONE_EXISTS",
                                        List.of("field=phone"));
                }

                if (emailChanged) {
                        user.setEmail(normalizedNewEmail);
                }
                if (nameChanged) {
                        user.setFullName(newNameTrimmed);
                }
                if (phoneChanged) {
                        user.setPhone(newPhoneValue);
                }
                user.store();
                log.info("Profile updated userId={}", userId);
                return getCurrentUser(userId);
        }

        @Transactional
        public void changePassword(UUID userId, ChangePasswordRequest request) {
                log.info("Change password request userId={}", userId);
                UsersRecord user = dsl.selectFrom(USERS).where(USERS.ID.eq(userId)).fetchOne();
                if (user == null) {
                        throw new AuthException("User not found", HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
                }
                if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
                        log.warn("Change password failed: wrong current password userId={}", userId);
                        throw new AuthException("Current password is incorrect", HttpStatus.BAD_REQUEST,
                                        "WRONG_CURRENT_PASSWORD");
                }
                if (request.getNewPassword().equals(request.getCurrentPassword())) {
                        log.warn("Change password rejected: new password same as current userId={}", userId);
                        throw new AuthException(
                                        "New password must be different from your current password.",
                                        HttpStatus.BAD_REQUEST,
                                        "SAME_PASSWORD");
                }
                dsl.update(USERS)
                                .set(USERS.PASSWORD_HASH, passwordEncoder.encode(request.getNewPassword()))
                                .where(USERS.ID.eq(userId))
                                .execute();
                log.info("Password changed userId={}", userId);
        }

        @Transactional
        public AuthResponse refresh(String refreshToken) {
                log.debug("Refresh token request");
                RefreshTokensRecord tokenRecord = dsl.selectFrom(REFRESH_TOKENS)
                                .where(REFRESH_TOKENS.TOKEN.eq(refreshToken))
                                .fetchOne();

                if (tokenRecord == null || tokenRecord.getRevoked()
                                || tokenRecord.getExpiresAt().isBefore(OffsetDateTime.now())) {
                        log.warn("Refresh rejected: invalid or expired token");
                        throw new AuthException("Invalid or expired refresh token", HttpStatus.UNAUTHORIZED,
                                        "INVALID_REFRESH_TOKEN");
                }

                // Revoke old token (Rotation)
                dsl.update(REFRESH_TOKENS)
                                .set(REFRESH_TOKENS.REVOKED, true)
                                .where(REFRESH_TOKENS.ID.eq(tokenRecord.getId()))
                                .execute();

                UsersRecord user = dsl.selectFrom(USERS)
                                .where(USERS.ID.eq(tokenRecord.getUserId()))
                                .fetchOne();

                log.info("Token refreshed userId={}", user.getId());
                return loginWithUser(user);
        }

        @Transactional
        public void logout(String refreshToken) {
                if (refreshToken == null) {
                        log.info("Logout: no refresh token supplied");
                        return;
                }
                log.info("Logout: revoking refresh token");
                dsl.update(REFRESH_TOKENS)
                                .set(REFRESH_TOKENS.REVOKED, true)
                                .where(REFRESH_TOKENS.TOKEN.eq(refreshToken))
                                .execute();
        }

        private Set<String> roleCodesForUser(UUID userId) {
                return dsl.select(ROLES.CODE)
                                .from(ROLES)
                                .join(USER_ROLES).on(ROLES.ID.eq(USER_ROLES.ROLE_ID))
                                .where(USER_ROLES.USER_ID.eq(userId))
                                .fetchSet(ROLES.CODE);
        }

        private AuthResponse loginWithUser(UsersRecord user) {
                Set<String> roles = roleCodesForUser(user.getId());

                String accessToken = jwtService.generateAccessToken(user.getId().toString(), Map.of("roles", roles));
                String refreshToken = jwtService.generateRefreshToken(user.getId().toString());

                saveRefreshToken(user.getId(), refreshToken);

                return AuthResponse.builder()
                                .accessToken(accessToken)
                                .refreshToken(refreshToken)
                                .tokenType("Bearer")
                                .expiresIn(jwtProperties.getAccessTokenExpiryMs() / 1000)
                                .userId(user.getId().toString())
                                .email(user.getEmail())
                                .roles(roles)
                                .build();
        }

        private void saveRefreshToken(UUID userId, String token) {
                dsl.insertInto(REFRESH_TOKENS)
                                .set(REFRESH_TOKENS.ID, UUID.randomUUID())
                                .set(REFRESH_TOKENS.USER_ID, userId)
                                .set(REFRESH_TOKENS.TOKEN, token)
                                .set(REFRESH_TOKENS.EXPIRES_AT, OffsetDateTime.now().plusDays(7))
                                .execute();
        }

        @SneakyThrows
        private void saveToOutbox(String type, Object payload) {
                dsl.insertInto(OUTBOX)
                                .set(OUTBOX.ID, UUID.randomUUID())
                                .set(OUTBOX.EVENT_TYPE, type)
                                .set(OUTBOX.PAYLOAD, JSON.valueOf(objectMapper.valueToTree(payload).toString()))
                                .execute();
        }
}
