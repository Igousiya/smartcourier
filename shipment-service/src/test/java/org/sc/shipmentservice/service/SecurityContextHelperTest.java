package org.sc.shipmentservice.service;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sc.common.error.ServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityContextHelperTest {

    @Mock
    private DSLContext dsl;

    @InjectMocks
    private SecurityContextHelper helper;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentUserId_whenSecurityContextEmpty_throws() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> helper.currentUserId())
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void currentUserId_returnsSubjectAsUuid() {
        UUID userId = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()));

        assertThat(helper.currentUserId()).isEqualTo(userId);
    }

    @Test
    void currentUserId_whenNotAuthenticated_throws() {
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), null, List.of());
        auth.setAuthenticated(false);
        SecurityContextHolder.getContext().setAuthentication(auth);

        assertThatThrownBy(() -> helper.currentUserId())
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void currentUserId_whenSubjectNotUuid_throwsInvalidContext() {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("not-a-uuid", null, List.of()));

        assertThatThrownBy(() -> helper.currentUserId())
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo("INVALID_SECURITY_CONTEXT");
    }

    @Test
    void requireCourierEntityId_whenNoCourierRow_throws() {
        UUID userId = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()));
        when(dsl.fetchOne(eq("select id from courier where user_id = ?"), eq(userId))).thenReturn(null);

        assertThatThrownBy(() -> helper.requireCourierEntityId())
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo("NOT_A_COURIER");
    }

    @Test
    void requireCourierEntityId_returnsCourierId() {
        UUID userId = UUID.randomUUID();
        UUID courierId = UUID.randomUUID();
        Record row = org.mockito.Mockito.mock(Record.class);
        when(row.get("id", UUID.class)).thenReturn(courierId);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()));
        when(dsl.fetchOne(eq("select id from courier where user_id = ?"), eq(userId))).thenReturn(row);

        assertThat(helper.requireCourierEntityId()).isEqualTo(courierId);
    }
}
