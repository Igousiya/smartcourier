package org.sc.authservice.service;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.sc.authservice.dto.AuthDtos.AuthResponse;
import org.sc.authservice.dto.AuthDtos.ChangePasswordRequest;
import org.sc.authservice.dto.AuthDtos.CurrentUserResponse;
import org.sc.authservice.dto.AuthDtos.LoginRequest;
import org.sc.authservice.dto.AuthDtos.RegisterRequest;
import org.sc.authservice.dto.AuthDtos.RegisterResponse;
import org.sc.authservice.dto.AuthDtos.UpdateProfileRequest;
import org.sc.authservice.exception.AuthException;
import org.sc.authservice.jooq.tables.records.RefreshTokensRecord;
import org.sc.authservice.jooq.tables.records.UsersRecord;
import org.sc.authservice.security.JwtProperties;
import org.sc.authservice.security.JwtService;
import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.sc.authservice.jooq.Tables.USERS;
import static org.sc.authservice.jooq.Tables.REFRESH_TOKENS;

/**
 * Pure unit tests for {@link AuthService} — no Spring context loaded.
 *
 * <h2>jOOQ mocking strategy</h2>
 * jOOQ's fluent DSL has overloaded {@code set(Field<T>, T)},
 * {@code set(Field<T>, Field<T>)}
 * and {@code set(Field<T>, Select<?>)} methods. Java's type-inference cannot
 * disambiguate
 * {@code any(Field.class), any()} at compile time, making direct
 * {@code when(step.set(…))}
 * stubs impossible.
 * <p>
 * Solution: use {@code @Mock(answer = RETURNS_DEEP_STUBS)} on
 * {@link DSLContext}.
 * This makes <em>every intermediate step</em> in a chain (e.g.
 * {@code .where(…)},
 * {@code .set(…)}) automatically return a Mockito proxy without us writing any
 * stub for
 * those calls. We only stub the <em>terminal</em> operations that actually
 * return a value
 * ({@code fetchOne()}, {@code execute()}, {@code fetchSet()}, etc.) using
 * {@code doAnswer(inv -> value)} — which is also type-safe because it is not
 * parameterised.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AuthService — Unit Tests")
class AuthServiceTest {

    /** Deep stubs: every intermediate jOOQ chain call auto-returns a proxy. */
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    DSLContext dsl;

    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    JwtService jwtService;
    @Mock
    JwtProperties jwtProperties;
    @Mock
    ObjectMapper objectMapper;

    @InjectMocks
    AuthService authService;

    // ── constants ─────────────────────────────────────────────────────────
    static final UUID USER_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    static final String EMAIL = "alice@example.com";
    static final String RAW_PASS = "P@ssw0rd!";
    static final String HASHED_PASS = "$2a$10$fakehashedpassword";
    static final String ACCESS_TOKEN = "access.jwt.token";
    static final String REFRESH_TOKEN = "refresh.jwt.token";

    // ══════════════════════════════════════════════════════════════════════
    // Shared stub helpers
    // ══════════════════════════════════════════════════════════════════════

    /** Fully-enabled UsersRecord stub. */
    UsersRecord mockUser() {
        UsersRecord u = mock(UsersRecord.class);
        lenient().when(u.getId()).thenReturn(USER_ID);
        lenient().when(u.getEmail()).thenReturn(EMAIL);
        lenient().when(u.getFullName()).thenReturn("Alice Smith");
        lenient().when(u.getPhone()).thenReturn("+919876543210");
        lenient().when(u.getEnabled()).thenReturn(true);
        lenient().when(u.getLockedUntil()).thenReturn(null);
        lenient().when(u.getFailedLoginAttempts()).thenReturn(0);
        lenient().when(u.getPasswordHash()).thenReturn(HASHED_PASS);
        return u;
    }

    /**
     * Stubs {@code dsl.selectFrom(ANY).where(ANY).fetchOne()} to return
     * {@code result}.
     *
     * <b>Pattern</b>: capture the proxy in a local var, then stub via
     * {@code doAnswer}.
     * Mockito requires the argument of {@code .when(x)} to be a plain mock
     * reference;
     * passing a chained expression opens a new stubbing context →
     * UnfinishedStubbingException.
     */
    /**
     * Stubs {@code dsl.selectFrom(USERS).where(…).fetchOne()}. Uses the concrete {@code USERS}
     * table so it does not collide with other {@code selectFrom} chains (e.g. refresh tokens).
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void stubFetchOne(Object result) {
        stubFetchOneFromTable(USERS, result);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    void stubFetchOneFromTable(TableLike<?> table, Object result) {
        SelectConditionStep proxy = (SelectConditionStep) dsl.selectFrom(table).where(any(Condition.class));
        doAnswer(inv -> result).when(proxy).fetchOne();
    }

    /** Stubs {@code dsl.fetchExists(table, condition)}. */
    void stubFetchExists(boolean value) {
        doReturn(value).when(dsl).fetchExists(any(Table.class), any(Condition.class));
    }

    /**
     * Stubs INSERT chain: captures proxies step-by-step, then stubs terminal
     * execute().
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void stubInsert() {
        InsertSetStep setStep = (InsertSetStep) dsl.insertInto(any(Table.class));
        InsertSetMoreStep moreStep = (InsertSetMoreStep) setStep.set(any(Field.class), any(Object.class));
        doAnswer(inv -> 1).when(moreStep).execute();
    }

    /**
     * Stubs UPDATE chain: captures proxies step-by-step, then stubs terminal
     * execute().
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void stubUpdate() {
        UpdateSetFirstStep first = (UpdateSetFirstStep) dsl.update(any(Table.class));
        UpdateSetMoreStep more = (UpdateSetMoreStep) first.set(any(Field.class), any(Object.class));
        UpdateConditionStep cond = (UpdateConditionStep) more.where(any(Condition.class));
        doAnswer(inv -> 1).when(cond).execute();
    }

    /**
     * Stubs role-code query and role-ID lookup, each via the capture-first pattern.
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void stubRoles(Set<String> codes) {
        // ── fetchSet (roleCodesForUser) ────────────────────────────────────
        SelectSelectStep selStep = (SelectSelectStep) dsl.select(any(Field.class));
        SelectJoinStep fromStep = (SelectJoinStep) selStep.from(any(Table.class));
        SelectOnStep<?> joinOn = (SelectOnStep<?>) fromStep.join(any(TableLike.class));
        SelectOnConditionStep<?> joined = (SelectOnConditionStep<?>) joinOn.on(any(Condition.class));
        SelectConditionStep whereCod = (SelectConditionStep) joined.where(any(Condition.class));
        doAnswer(inv -> codes).when(whereCod).fetchSet(any(Field.class));

        // ── fetchOneInto (role-ID lookup in register) ──────────────────────
        SelectConditionStep idCond = (SelectConditionStep) fromStep.where(any(Condition.class));
        doAnswer(inv -> 1).when(idCond).fetchOneInto(Integer.class);
    }

    /** Stubs JWT service + properties. */
    void stubJwt() {
        doReturn(ACCESS_TOKEN).when(jwtService).generateAccessToken(anyString(), anyMap());
        doReturn(REFRESH_TOKEN).when(jwtService).generateRefreshToken(anyString());
        doReturn(900_000L).when(jwtProperties).getAccessTokenExpiryMs();
    }

    /** All stubs required for a successful login flow. */
    void stubLoginFlow(UsersRecord user) {
        stubFetchOne(user);
        doReturn(true).when(passwordEncoder).matches(anyString(), anyString());
        stubUpdate();
        stubRoles(Set.of("CUSTOMER"));
        stubJwt();
        stubInsert();
    }

    // ══════════════════════════════════════════════════════════════════════
    // register()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("register()")
    class RegisterTests {

        RegisterRequest validReq() {
            return RegisterRequest.builder()
                    .email(EMAIL).password(RAW_PASS).fullName("Alice Smith").build();
        }

        @BeforeEach
        void arrange() throws Exception {
            stubFetchExists(false);
            doReturn(HASHED_PASS).when(passwordEncoder).encode(anyString());
            doReturn(JsonNodeFactory.instance.objectNode()).when(objectMapper).valueToTree(any());
            stubInsert();
            stubRoles(Set.of("CUSTOMER"));
        }

        @Test
        @DisplayName("given valid request, when register, then RegisterResponse has userId, email, roles (no tokens)")
        void givenValidRequest_whenRegister_thenReturnsRegisterResponseWithoutTokens() {
            RegisterResponse r = authService.register(validReq());

            assertThat(r.getUserId()).isNotBlank();
            assertThat(r.getEmail()).isEqualTo(EMAIL);
            assertThat(r.getRoles()).contains("CUSTOMER");
        }

        @Test
        @DisplayName("given request with no roles, when register, then encode() is called (user inserted)")
        void givenNoRoles_whenRegister_thenPasswordIsEncoded() {
            authService.register(validReq());
            verify(passwordEncoder, atLeastOnce()).encode(RAW_PASS);
        }

        @Test
        @DisplayName("given explicit ADMIN role in request, when register, then succeeds without error")
        void givenExplicitAdminRole_whenRegister_thenSucceeds() {
            RegisterRequest req = RegisterRequest.builder()
                    .email(EMAIL).password(RAW_PASS).fullName("Admin")
                    .roles(Set.of("ADMIN")).build();
            assertThatCode(() -> authService.register(req)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("given email already registered, when register, then throws AuthException CONFLICT / USER_EXISTS")
        void givenEmailAlreadyRegistered_whenRegister_thenThrowsConflict() {
            stubFetchExists(true);

            AuthException ex = catchThrowableOfType(
                    () -> authService.register(validReq()), AuthException.class);

            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("USER_EXISTS");
            assertThat(ex.getDetails()).containsExactly("field=email");
        }

        @Test
        @DisplayName("given phone already registered, when register, then throws AuthException CONFLICT / PHONE_EXISTS")
        void givenPhoneAlreadyRegistered_whenRegister_thenThrowsConflict() {
            RegisterRequest req = RegisterRequest.builder()
                    .email("other@example.com")
                    .password(RAW_PASS)
                    .fullName("Bob")
                    .phone("+915550001111")
                    .build();
            when(dsl.fetchExists(any(Table.class), any(Condition.class))).thenReturn(false, true);

            AuthException ex = catchThrowableOfType(() -> authService.register(req), AuthException.class);

            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("PHONE_EXISTS");
            assertThat(ex.getMessage()).containsIgnoringCase("phone");
            assertThat(ex.getDetails()).containsExactly("field=phone");
        }

        @Test
        @DisplayName("given email and phone already registered, when register, then throws EMAIL_AND_PHONE_EXIST with both details")
        void givenEmailAndPhoneAlreadyRegistered_whenRegister_thenThrowsCombinedConflict() {
            RegisterRequest req = RegisterRequest.builder()
                    .email(EMAIL)
                    .password(RAW_PASS)
                    .fullName("Bob")
                    .phone("+915550001111")
                    .build();
            when(dsl.fetchExists(any(Table.class), any(Condition.class))).thenReturn(true, true);

            AuthException ex = catchThrowableOfType(() -> authService.register(req), AuthException.class);

            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("EMAIL_AND_PHONE_EXIST");
            assertThat(ex.getDetails()).containsExactlyInAnyOrder("field=email", "field=phone");
            assertThat(ex.getMessage()).containsIgnoringCase("email");
            assertThat(ex.getMessage()).containsIgnoringCase("phone");
        }

        @Test
        @DisplayName("given DB throws on insertInto, when register, then RuntimeException propagates")
        void givenDbFailsOnInsert_whenRegister_thenRuntimeExceptionPropagates() {
            doThrow(new RuntimeException("DB down")).when(dsl).insertInto(any(Table.class));

            assertThatThrownBy(() -> authService.register(validReq()))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("DB down");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // login()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("login()")
    class LoginTests {

        LoginRequest req() {
            return LoginRequest.builder().email(EMAIL).password(RAW_PASS).build();
        }

        @Test
        @DisplayName("given valid credentials, when login, then tokens returned and counter reset")
        void givenValidCredentials_whenLogin_thenTokensReturnedAndCounterReset() {
            stubLoginFlow(mockUser());
            AuthResponse r = authService.login(req());

            assertThat(r.getAccessToken()).isEqualTo(ACCESS_TOKEN);
            assertThat(r.getRefreshToken()).isEqualTo(REFRESH_TOKEN);
            assertThat(r.getUserId()).isEqualTo(USER_ID.toString());
            verify(dsl, atLeastOnce()).update(any(Table.class));
        }

        @Test
        @DisplayName("given unknown email (user not found), when login, then throws UNAUTHORIZED / INVALID_CREDENTIALS")
        void givenUnknownEmail_whenLogin_thenThrowsUnauthorized() {
            stubFetchOne(null);

            AuthException ex = catchThrowableOfType(() -> authService.login(req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(ex.getCode()).isEqualTo("INVALID_CREDENTIALS");
        }

        @Test
        @DisplayName("given disabled account, when login, then throws FORBIDDEN / ACCOUNT_DISABLED")
        void givenDisabledAccount_whenLogin_thenThrowsForbidden() {
            UsersRecord u = mockUser();
            when(u.getEnabled()).thenReturn(false);
            stubFetchOne(u);

            AuthException ex = catchThrowableOfType(() -> authService.login(req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(ex.getCode()).isEqualTo("ACCOUNT_DISABLED");
        }

        @Test
        @DisplayName("given account locked until future time, when login, then throws FORBIDDEN / ACCOUNT_LOCKED")
        void givenLockedAccount_whenLogin_thenThrowsForbidden() {
            UsersRecord u = mockUser();
            when(u.getLockedUntil()).thenReturn(OffsetDateTime.now().plusHours(1));
            stubFetchOne(u);

            AuthException ex = catchThrowableOfType(() -> authService.login(req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(ex.getCode()).isEqualTo("ACCOUNT_LOCKED");
        }

        @Test
        @DisplayName("given lock expired in past, when login, then ignores lock and proceeds to password check")
        void givenExpiredLock_whenLogin_thenIgnoresLock() {
            UsersRecord u = mockUser();
            when(u.getLockedUntil()).thenReturn(OffsetDateTime.now().minusMinutes(5));
            stubLoginFlow(u);

            assertThatCode(() -> authService.login(req())).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("given wrong password, when login, then throws UNAUTHORIZED / INVALID_CREDENTIALS")
        void givenWrongPassword_whenLogin_thenThrowsInvalidCredentials() {
            stubFetchOne(mockUser());
            doReturn(false).when(passwordEncoder).matches(anyString(), anyString());
            stubUpdate(); // handleFailedLogin triggers update

            AuthException ex = catchThrowableOfType(() -> authService.login(req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(ex.getCode()).isEqualTo("INVALID_CREDENTIALS");
        }

        @Test
        @DisplayName("given 5th consecutive wrong password, when login, then account lock update is triggered")
        void givenFifthWrongPassword_whenLogin_thenLockUpdateTriggered() {
            UsersRecord u = mockUser();
            when(u.getFailedLoginAttempts()).thenReturn(4); // 5th attempt
            stubFetchOne(u);
            doReturn(false).when(passwordEncoder).matches(anyString(), anyString());
            stubUpdate();

            catchThrowableOfType(() -> authService.login(req()), AuthException.class);

            verify(dsl, atLeastOnce()).update(any(Table.class));
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // getCurrentUser()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("getCurrentUser()")
    class GetCurrentUserTests {

        @Test
        @DisplayName("given existing userId, when getCurrentUser, then returns fully-populated response")
        void givenExistingUserId_whenGetCurrentUser_thenFullResponseReturned() {
            stubFetchOne(mockUser());
            stubRoles(Set.of("CUSTOMER", "ADMIN"));

            CurrentUserResponse r = authService.getCurrentUser(USER_ID);

            assertThat(r.getUserId()).isEqualTo(USER_ID.toString());
            assertThat(r.getEmail()).isEqualTo(EMAIL);
            assertThat(r.getRoles()).containsExactlyInAnyOrder("CUSTOMER", "ADMIN");
            assertThat(r.isEnabled()).isTrue();
        }

        @Test
        @DisplayName("given unknown userId, when getCurrentUser, then throws NOT_FOUND / USER_NOT_FOUND")
        void givenUnknownUserId_whenGetCurrentUser_thenThrowsNotFound() {
            stubFetchOne(null);

            AuthException ex = catchThrowableOfType(
                    () -> authService.getCurrentUser(USER_ID), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(ex.getCode()).isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("given user with no roles, when getCurrentUser, then roles set is empty")
        void givenUserWithNoRoles_whenGetCurrentUser_thenRolesIsEmpty() {
            stubFetchOne(mockUser());
            stubRoles(Set.of());

            CurrentUserResponse r = authService.getCurrentUser(USER_ID);
            assertThat(r.getRoles()).isEmpty();
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // updateProfile()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("updateProfile()")
    class UpdateProfileTests {

        @Test
        @DisplayName("given user not found, when updateProfile, then throws NOT_FOUND / USER_NOT_FOUND")
        void givenUserNotFound_whenUpdateProfile_thenThrowsNotFound() {
            stubFetchOne(null);

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID,
                            UpdateProfileRequest.builder().fullName("X").build()),
                    AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(ex.getCode()).isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("given new email already taken by other user, when updateProfile, then throws CONFLICT / EMAIL_EXISTS")
        void givenEmailTakenByOtherUser_whenUpdateProfile_thenThrowsEmailExists() {
            stubFetchOne(mockUser());
            stubFetchExists(true);

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID,
                            UpdateProfileRequest.builder().email("taken@e.com").build()),
                    AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("EMAIL_EXISTS");
            assertThat(ex.getDetails()).containsExactly("field=email");
        }

        @Test
        @DisplayName("given new email and phone each taken by others, when updateProfile, then throws EMAIL_AND_PHONE_EXIST")
        void givenEmailAndPhoneTakenByOthers_whenUpdateProfile_thenThrowsCombinedConflict() {
            stubFetchOne(mockUser());
            when(dsl.fetchExists(any(Table.class), any(Condition.class))).thenReturn(true, true);

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(
                            USER_ID,
                            UpdateProfileRequest.builder()
                                    .email("taken@e.com")
                                    .phone("+919999999999")
                                    .build()),
                    AuthException.class);

            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("EMAIL_AND_PHONE_EXIST");
            assertThat(ex.getDetails()).containsExactlyInAnyOrder("field=email", "field=phone");
        }

        @Test
        @DisplayName("given blank phone in request, when updateProfile, then phone is set to null on the record")
        void givenBlankPhone_whenUpdateProfile_thenPhoneSetToNull() {
            UsersRecord u = mockUser();
            stubFetchOne(u);
            stubFetchExists(false);
            stubRoles(Set.of("CUSTOMER"));

            authService.updateProfile(USER_ID, UpdateProfileRequest.builder().phone("").build());

            verify(u).setPhone(null);
        }

        @Test
        @DisplayName("given phone already used by another user, when updateProfile, then throws CONFLICT / PHONE_EXISTS")
        void givenPhoneUsedByOtherUser_whenUpdateProfile_thenThrowsPhoneExists() {
            stubFetchOne(mockUser());
            stubFetchExists(true);

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID,
                            UpdateProfileRequest.builder().phone("+918888888888").build()),
                    AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getCode()).isEqualTo("PHONE_EXISTS");
            assertThat(ex.getDetails()).containsExactly("field=phone");
        }

        @Test
        @DisplayName("given fullName with surrounding whitespace, when updateProfile, then name is trimmed on the record")
        void givenFullNameWithWhitespace_whenUpdateProfile_thenNameIsTrimmed() {
            UsersRecord u = mockUser();
            stubFetchOne(u);
            stubFetchExists(false);
            stubRoles(Set.of("CUSTOMER"));

            authService.updateProfile(USER_ID,
                    UpdateProfileRequest.builder().fullName("  Alice Bob  ").build());

            verify(u).setFullName("Alice Bob");
        }

        @Test
        @DisplayName("given fullName unchanged from current, when updateProfile, then throws BAD_REQUEST / PROFILE_UNCHANGED")
        void givenFullNameUnchanged_whenUpdateProfile_thenThrowsProfileUnchanged() {
            stubFetchOne(mockUser());

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID,
                            UpdateProfileRequest.builder().fullName("Alice Smith").build()),
                    AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(ex.getCode()).isEqualTo("PROFILE_UNCHANGED");
        }

        @Test
        @DisplayName("given email same as current (case-insensitive), when updateProfile, then throws PROFILE_UNCHANGED")
        void givenEmailSameAsCurrent_whenUpdateProfile_thenThrowsProfileUnchanged() {
            stubFetchOne(mockUser());

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID,
                            UpdateProfileRequest.builder().email("Alice@Example.COM").build()),
                    AuthException.class);
            assertThat(ex.getCode()).isEqualTo("PROFILE_UNCHANGED");
        }

        @Test
        @DisplayName("given blank phone when profile already has no phone, when updateProfile, then throws PROFILE_UNCHANGED")
        void givenBlankPhone_whenAlreadyNoPhone_whenUpdateProfile_thenThrowsProfileUnchanged() {
            UsersRecord u = mockUser();
            lenient().when(u.getPhone()).thenReturn(null);
            stubFetchOne(u);

            AuthException ex = catchThrowableOfType(
                    () -> authService.updateProfile(USER_ID, UpdateProfileRequest.builder().phone("").build()),
                    AuthException.class);
            assertThat(ex.getCode()).isEqualTo("PROFILE_UNCHANGED");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // changePassword()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("changePassword()")
    class ChangePasswordTests {

        ChangePasswordRequest req() {
            return ChangePasswordRequest.builder()
                    .currentPassword(RAW_PASS).newPassword("N3wS3cur3!").build();
        }

        @Test
        @DisplayName("given correct current password, when changePassword, then new password is encoded and persisted")
        void givenCorrectCurrentPassword_whenChangePassword_thenPasswordUpdated() {
            stubFetchOne(mockUser());
            doReturn(true).when(passwordEncoder).matches(RAW_PASS, HASHED_PASS);
            doReturn("$2a$newhash").when(passwordEncoder).encode("N3wS3cur3!");
            stubUpdate();

            authService.changePassword(USER_ID, req());

            verify(passwordEncoder).encode("N3wS3cur3!");
            verify(dsl, atLeastOnce()).update(any(Table.class));
        }

        @Test
        @DisplayName("given wrong current password, when changePassword, then throws BAD_REQUEST / WRONG_CURRENT_PASSWORD")
        void givenWrongCurrentPassword_whenChangePassword_thenThrowsBadRequest() {
            stubFetchOne(mockUser());
            doReturn(false).when(passwordEncoder).matches(anyString(), anyString());

            AuthException ex = catchThrowableOfType(
                    () -> authService.changePassword(USER_ID, req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(ex.getCode()).isEqualTo("WRONG_CURRENT_PASSWORD");
        }

        @Test
        @DisplayName("given user not found, when changePassword, then throws NOT_FOUND / USER_NOT_FOUND")
        void givenUserNotFound_whenChangePassword_thenThrowsNotFound() {
            stubFetchOne(null);

            AuthException ex = catchThrowableOfType(
                    () -> authService.changePassword(USER_ID, req()), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(ex.getCode()).isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("given new password equals current, when changePassword, then throws BAD_REQUEST / SAME_PASSWORD")
        void givenNewPasswordEqualsCurrent_whenChangePassword_thenThrowsSamePassword() {
            stubFetchOne(mockUser());
            doReturn(true).when(passwordEncoder).matches(RAW_PASS, HASHED_PASS);

            ChangePasswordRequest same = ChangePasswordRequest.builder()
                    .currentPassword(RAW_PASS)
                    .newPassword(RAW_PASS)
                    .build();

            AuthException ex = catchThrowableOfType(
                    () -> authService.changePassword(USER_ID, same), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(ex.getCode()).isEqualTo("SAME_PASSWORD");
            verify(passwordEncoder, never()).encode(anyString());
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // refresh()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("refresh()")
    class RefreshTests {

        RefreshTokensRecord validToken() {
            RefreshTokensRecord r = mock(RefreshTokensRecord.class);
            lenient().when(r.getId()).thenReturn(UUID.randomUUID());
            lenient().when(r.getUserId()).thenReturn(USER_ID);
            lenient().when(r.getRevoked()).thenReturn(false);
            lenient().when(r.getExpiresAt()).thenReturn(OffsetDateTime.now().plusDays(7));
            return r;
        }

        @Test
        @DisplayName("given valid token, when refresh, then old token revoked and new pair issued")
        void givenValidToken_whenRefresh_thenOldRevokedAndNewIssued() {
            stubFetchOneFromTable(REFRESH_TOKENS, validToken());
            stubUpdate();
            stubFetchOne(mockUser());
            stubRoles(Set.of("CUSTOMER"));
            stubJwt();
            stubInsert();

            AuthResponse r = authService.refresh(REFRESH_TOKEN);

            assertThat(r.getAccessToken()).isEqualTo(ACCESS_TOKEN);
            assertThat(r.getRefreshToken()).isEqualTo(REFRESH_TOKEN);
            verify(dsl, atLeastOnce()).update(any(Table.class));
        }

        @Test
        @DisplayName("given token not found (null), when refresh, then throws UNAUTHORIZED / INVALID_REFRESH_TOKEN")
        void givenTokenNotFound_whenRefresh_thenThrowsUnauthorized() {
            stubFetchOneFromTable(REFRESH_TOKENS, null);

            AuthException ex = catchThrowableOfType(
                    () -> authService.refresh(REFRESH_TOKEN), AuthException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN");
        }

        @Test
        @DisplayName("given revoked token, when refresh, then throws UNAUTHORIZED / INVALID_REFRESH_TOKEN")
        void givenRevokedToken_whenRefresh_thenThrowsUnauthorized() {
            RefreshTokensRecord r = validToken();
            when(r.getRevoked()).thenReturn(true);
            stubFetchOneFromTable(REFRESH_TOKENS, r);

            AuthException ex = catchThrowableOfType(
                    () -> authService.refresh(REFRESH_TOKEN), AuthException.class);
            assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN");
        }

        @Test
        @DisplayName("given expired token (expiresAt in past), when refresh, then throws UNAUTHORIZED / INVALID_REFRESH_TOKEN")
        void givenExpiredToken_whenRefresh_thenThrowsUnauthorized() {
            RefreshTokensRecord r = validToken();
            when(r.getExpiresAt()).thenReturn(OffsetDateTime.now().minusDays(1));
            stubFetchOneFromTable(REFRESH_TOKENS, r);

            AuthException ex = catchThrowableOfType(
                    () -> authService.refresh(REFRESH_TOKEN), AuthException.class);
            assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN");
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // logout()
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("logout()")
    class LogoutTests {

        @Test
        @DisplayName("given valid token, when logout, then DB update executed to revoke it")
        void givenValidToken_whenLogout_thenTokenRevoked() {
            stubUpdate();
            authService.logout(REFRESH_TOKEN);
            verify(dsl).update(any(Table.class));
        }

        @Test
        @DisplayName("given null token, when logout, then NO database interaction occurs")
        void givenNullToken_whenLogout_thenNoDatabaseInteraction() {
            authService.logout(null);
            verify(dsl, never()).update(any(Table.class));
        }

        @Test
        @DisplayName("given empty string token, when logout, then proceeds gracefully (no exception)")
        void givenEmptyToken_whenLogout_thenProceedsGracefully() {
            stubUpdate();
            assertThatCode(() -> authService.logout("")).doesNotThrowAnyException();
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // getUsers() — sort-string validation and pagination clamping
    // ══════════════════════════════════════════════════════════════════════
    @Nested
    @DisplayName("getUsers() — sort validation + pagination clamping")
    class GetUsersTests {

        /**
         * Stubs the user-list {@code fetch()} and returns the {@code orderBy} deep-stub proxy.
         * Callers must {@code verify(thatProxy).limit(n)} — a fresh
         * {@code dsl.selectFrom(…).orderBy(…)} in verify() is a different mock instance.
         */
        @SuppressWarnings({ "unchecked", "rawtypes" })
        SelectSeekStep1 stubUserListQuery() {
            SelectWhereStep fromUsers = (SelectWhereStep) dsl.selectFrom(USERS);
            SelectSeekStep1 afterOrderBy = (SelectSeekStep1) fromUsers.orderBy(any(SortField.class));
            ResultQuery rq = (ResultQuery) afterOrderBy.limit(anyInt()).offset(anyLong());
            Result emptyResult = mock(Result.class);
            lenient().when(emptyResult.map(any())).thenReturn(List.of());
            doAnswer(inv -> emptyResult).when(rq).fetch();
            return afterOrderBy;
        }

        @Test
        @DisplayName("given sort without comma, when getUsers, then throws BAD_REQUEST / AUTH_VALIDATION")
        void givenSortWithoutComma_whenGetUsers_thenThrowsBadRequest() {
            ServiceException ex = catchThrowableOfType(
                    () -> authService.getUsers(0, 10, "email"), ServiceException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(ex.getCode()).isEqualTo("AUTH_VALIDATION");
        }

        @Test
        @DisplayName("given invalid sort direction 'sideways', when getUsers, then throws BAD_REQUEST")
        void givenInvalidSortDirection_whenGetUsers_thenThrowsBadRequest() {
            ServiceException ex = catchThrowableOfType(
                    () -> authService.getUsers(0, 10, "email,sideways"), ServiceException.class);
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        @DisplayName("given unsupported sort field 'username', when getUsers, then throws BAD_REQUEST with helpful message")
        void givenUnsupportedSortField_whenGetUsers_thenThrowsBadRequestWithMessage() {
            ServiceException ex = catchThrowableOfType(
                    () -> authService.getUsers(0, 10, "username,asc"), ServiceException.class);
            assertThat(ex.getMessage()).contains("Unsupported sort field");
        }

        @Test
        @DisplayName("given uppercase sort direction 'ASC', when getUsers, then accepted as valid")
        void givenUppercaseSortDirection_whenGetUsers_thenAccepted() {
            stubUserListQuery();
            assertThatCode(() -> authService.getUsers(0, 5, "email,ASC")).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("given size=0, when getUsers, then page size is clamped to 1")
        void givenSizeZero_whenGetUsers_thenClampedToOne() {
            SelectSeekStep1 orderByStep = stubUserListQuery();
            authService.getUsers(0, 0, "email,asc");
            verify(orderByStep).limit(1);
        }

        @Test
        @DisplayName("given size=9999, when getUsers, then page size is clamped to 100")
        void givenSizeOverMax_whenGetUsers_thenClampedTo100() {
            SelectSeekStep1 orderByStep = stubUserListQuery();
            authService.getUsers(0, 9999, "email,asc");
            verify(orderByStep).limit(100);
        }

        @Test
        @DisplayName("given all four supported sort fields, when getUsers, then none throw an exception")
        void givenAllSupportedSortFields_whenGetUsers_thenNoneThrow() {
            for (String field : List.of("createdAt", "email", "fullName", "id")) {
                stubUserListQuery();
                assertThatCode(() -> authService.getUsers(0, 5, field + ",asc"))
                        .as("Sort field '%s,asc' should be accepted", field)
                        .doesNotThrowAnyException();
            }
        }
    }
}
