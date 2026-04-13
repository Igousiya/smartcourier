package org.sc.notificationservice.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.sc.common.error.ServiceException;
import org.sc.notificationservice.domain.StoredNotification;
import org.sc.notificationservice.domain.StoredTemplate;
import org.sc.notificationservice.dto.NotificationDtos;
import org.sc.notificationservice.repository.NotificationJdbcRepository;
import org.sc.notificationservice.repository.NotificationTemplateJdbcRepository;
import org.sc.notificationservice.support.SecurityContextHelper;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock
    private NotificationJdbcRepository notifications;

    @Mock
    private NotificationTemplateJdbcRepository templates;

    @Mock
    private SecurityContextHelper security;

    @InjectMocks
    private NotificationService notificationService;

    private final UUID userA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private final UUID userB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private final UUID notifId = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Test
    void send_deniedWhenNotAdminOrSystem() {
        when(security.isAdmin()).thenReturn(false);
        when(security.isSystem()).thenReturn(false);
        NotificationDtos.SendNotificationRequest req = new NotificationDtos.SendNotificationRequest();
        req.setUserId(userA);
        req.setChannel("EMAIL");
        req.setBody("x");

        assertThatThrownBy(() -> notificationService.send(req))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", "NOTIFICATION_SEND_FORBIDDEN");
        verify(notifications, never()).insert(any());
    }

    @Test
    void list_withoutUserId_nonAdmin_listsOwnNotifications() {
        when(security.isAdmin()).thenReturn(false);
        when(security.currentUserId()).thenReturn(userA);
        when(notifications.countByUserId(userA)).thenReturn(0L);
        when(notifications.findByUserIdPage(eq(userA), eq(10), eq(0))).thenReturn(List.of());

        var page = notificationService.list(null, 0, 10);
        assertThat(page.getTotalElements()).isZero();
        verify(notifications).findByUserIdPage(eq(userA), eq(10), eq(0));
    }

    @Test
    void listByUser_deniedWhenOtherUser() {
        when(security.isAdmin()).thenReturn(false);
        when(security.currentUserId()).thenReturn(userA);

        assertThatThrownBy(() -> notificationService.list(userB, 0, 10))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", "NOTIFICATION_ACCESS_DENIED");
    }

    @Test
    void listByUser_okWhenOwnUser() {
        when(security.isAdmin()).thenReturn(false);
        when(security.currentUserId()).thenReturn(userA);
        when(notifications.countByUserId(userA)).thenReturn(0L);
        when(notifications.findByUserIdPage(eq(userA), eq(10), eq(0))).thenReturn(List.of());

        var page = notificationService.list(userA, 0, 10);
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getContent()).isEmpty();
    }

    @Test
    void listForOrder_nonAdmin_filtersByCurrentUserAndOrder() {
        UUID orderId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        when(security.isAdmin()).thenReturn(false);
        when(security.currentUserId()).thenReturn(userA);
        when(notifications.countByUserIdAndOrderId(userA, orderId)).thenReturn(1L);
        StoredNotification row = sampleRowForOrder(orderId, "order.confirmed");
        when(notifications.findByUserIdAndOrderIdOrderByCreatedDesc(userA, orderId, 20, 0))
                .thenReturn(List.of(row));

        var page = notificationService.listForOrder(orderId, 0, 20);
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0).getSourceEvent()).isEqualTo("order.confirmed");
        verify(notifications, never()).findByOrderIdOrderByCreatedDesc(any(), anyInt(), anyInt());
    }

    @Test
    void listForOrder_admin_listsAllRecipientsForOrder() {
        UUID orderId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        when(security.isAdmin()).thenReturn(true);
        when(notifications.countByOrderId(orderId)).thenReturn(2L);
        StoredNotification n1 = sampleRowForOrder(orderId, "shipment.updated");
        StoredNotification n2 = sampleRowForOrder(orderId, "pricing.calculated");
        when(notifications.findByOrderIdOrderByCreatedDesc(orderId, 10, 0)).thenReturn(List.of(n1, n2));

        var page = notificationService.listForOrder(orderId, 0, 10);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).hasSize(2);
        verify(notifications, never())
                .findByUserIdAndOrderIdOrderByCreatedDesc(any(), any(), anyInt(), anyInt());
    }

    @Test
    void markRead_deniedForAdmin() {
        when(security.isAdmin()).thenReturn(true);

        assertThatThrownBy(() -> notificationService.markRead(notifId))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", "NOTIFICATION_READ_FORBIDDEN");
        verify(notifications, never()).markReadForUser(any(), any());
    }

    @Test
    void markRead_okWhenOwner() {
        when(security.isAdmin()).thenReturn(false);
        when(security.currentUserId()).thenReturn(userA);
        when(notifications.markReadForUser(notifId, userA)).thenReturn(1);

        notificationService.markRead(notifId);

        verify(notifications).markReadForUser(notifId, userA);
    }

    @Test
    void lookupByOrder_returnsNotificationWhenFound() {
        when(security.currentUserId()).thenReturn(userA);
        UUID orderId = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
        StoredNotification row = sampleRow("SENT");
        when(notifications.findLatestByUserIdAndOrderId(userA, orderId)).thenReturn(Optional.of(row));

        var res = notificationService.lookupByOrderId(orderId);
        assertThat(res.getNotification()).isNotNull();
        assertThat(res.getNotification().getId()).isEqualTo(notifId);
        assertThat(res.getMessage()).isNull();
    }

    @Test
    void lookupByOrder_returnsMessageWhenMissing() {
        when(security.currentUserId()).thenReturn(userA);
        UUID orderId = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
        when(notifications.findLatestByUserIdAndOrderId(userA, orderId)).thenReturn(Optional.empty());

        var res = notificationService.lookupByOrderId(orderId);
        assertThat(res.getNotification()).isNull();
        assertThat(res.getMessage()).isNotBlank();
    }

    @Test
    void createFromKafkaTemplate_skipsWhenTemplateMissing() {
        when(templates.findByCode("ORDER_CONFIRMED")).thenReturn(Optional.empty());

        notificationService.createFromKafkaTemplate(userA, "ORDER_CONFIRMED", java.util.Map.of(), "order.confirmed", null);

        verify(notifications, never()).insert(any());
    }

    @Test
    void createFromKafkaTemplate_insertsWhenTemplateExists() {
        StoredTemplate tpl = new StoredTemplate(
                1,
                "ORDER_CONFIRMED",
                "Order confirmed",
                "EMAIL",
                "S {{orderId}}",
                "B {{orderId}}",
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC));
        when(templates.findByCode("ORDER_CONFIRMED")).thenReturn(Optional.of(tpl));

        UUID linkedOrder = UUID.fromString("11111111-1111-1111-1111-111111111111");
        notificationService.createFromKafkaTemplate(
                userA, "ORDER_CONFIRMED", java.util.Map.of("orderId", "o1"), "order.confirmed", linkedOrder);

        verify(notifications)
                .insert(argThat(n -> n.orderId() != null && n.orderId().equals(linkedOrder)));
        verify(notifications).updateDispatchResult(any(), eq("SENT"), eq(null));
    }

    private StoredNotification sampleRow(String status) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new StoredNotification(
                notifId,
                userA,
                null,
                "EMAIL",
                "s",
                "b",
                status,
                null,
                null,
                0,
                null,
                "x",
                now,
                now);
    }

    private StoredNotification sampleRowForOrder(UUID orderId, String sourceEvent) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new StoredNotification(
                notifId,
                userA,
                orderId,
                "IN_APP",
                "sub",
                "body",
                "SENT",
                1,
                null,
                0,
                null,
                sourceEvent,
                now,
                now);
    }
}
