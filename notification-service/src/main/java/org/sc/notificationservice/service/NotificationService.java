package org.sc.notificationservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.sc.notificationservice.domain.StoredNotification;
import org.sc.notificationservice.domain.StoredTemplate;
import org.sc.notificationservice.dto.NotificationDtos;
import org.sc.notificationservice.error.NotificationProblems;
import org.sc.notificationservice.repository.NotificationJdbcRepository;
import org.sc.notificationservice.repository.NotificationTemplateJdbcRepository;
import org.sc.notificationservice.support.SecurityContextHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationJdbcRepository notifications;
    private final NotificationTemplateJdbcRepository templates;
    private final SecurityContextHelper security;

    @Transactional
    public NotificationDtos.NotificationResponse send(NotificationDtos.SendNotificationRequest request) {
        if (!security.isAdmin() && !security.isSystem()) {
            log.warn("Send notification denied: caller is neither ADMIN nor SYSTEM");
            throw NotificationProblems.sendForbidden();
        }
        Integer templateId = request.getTemplateId();
        if (templateId != null && templates.findById(templateId).isEmpty()) {
            throw NotificationProblems.templateNotFound(templateId);
        }
        String channel = request.getChannel().trim().toUpperCase();
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        StoredNotification row = new StoredNotification(
                id,
                request.getUserId(),
                request.getOrderId(),
                channel,
                request.getSubject(),
                request.getBody(),
                "PENDING",
                templateId,
                null,
                0,
                null,
                "api.send",
                now,
                now);
        notifications.insert(row);
        log.info("Queued notification id={} userId={} channel={} source=api.send", id, request.getUserId(), channel);
        dispatchStub(id);
        return map(require(id));
    }

    public NotificationDtos.PageResponse<NotificationDtos.NotificationResponse> list(UUID userIdFilter, int page, int size) {
        int safeSize = Math.min(100, Math.max(1, size));
        int p = Math.max(0, page);

        if (userIdFilter == null) {
            if (security.isAdmin()) {
                long total = notifications.countAll();
                List<StoredNotification> rows = notifications.findAllPage(safeSize, p * safeSize);
                return pageOf(rows, p, safeSize, total);
            }
            UUID me = security.currentUserId();
            long total = notifications.countByUserId(me);
            List<StoredNotification> rows = notifications.findByUserIdPage(me, safeSize, p * safeSize);
            return pageOf(rows, p, safeSize, total);
        }

        if (!security.isAdmin()) {
            UUID me = security.currentUserId();
            if (!userIdFilter.equals(me)) {
                log.warn("List notifications denied: userId={} actingUserId={}", userIdFilter, me);
                throw NotificationProblems.listOtherUserForbidden(userIdFilter);
            }
        }

        long total = notifications.countByUserId(userIdFilter);
        List<StoredNotification> rows = notifications.findByUserIdPage(userIdFilter, safeSize, p * safeSize);
        return pageOf(rows, p, safeSize, total);
    }

    /**
     * Notifications linked to the given order, newest first. Customers see only their own rows; administrators
     * see all recipients for that order.
     */
    public NotificationDtos.PageResponse<NotificationDtos.NotificationResponse> listForOrder(
            UUID orderId, int page, int size) {
        int safeSize = Math.min(100, Math.max(1, size));
        int p = Math.max(0, page);
        if (security.isAdmin()) {
            long total = notifications.countByOrderId(orderId);
            List<StoredNotification> rows =
                    notifications.findByOrderIdOrderByCreatedDesc(orderId, safeSize, p * safeSize);
            return pageOf(rows, p, safeSize, total);
        }
        UUID me = security.currentUserId();
        long total = notifications.countByUserIdAndOrderId(me, orderId);
        List<StoredNotification> rows =
                notifications.findByUserIdAndOrderIdOrderByCreatedDesc(me, orderId, safeSize, p * safeSize);
        return pageOf(rows, p, safeSize, total);
    }

    /**
     * Returns a single notification by id. Administrators may read any row; other users only their own
     * ({@code user_id} must match the authenticated user).
     */
    public NotificationDtos.NotificationResponse getById(UUID id) {
        StoredNotification row = notifications.findById(id).orElseThrow(() -> NotificationProblems.notificationNotFound(id));
        if (!security.isAdmin()) {
            UUID me = security.currentUserId();
            if (!row.userId().equals(me)) {
                throw NotificationProblems.notificationNotFound(id);
            }
        }
        return map(row);
    }

    public NotificationDtos.OrderNotificationResponse lookupByOrderId(UUID orderId) {
        UUID me = security.currentUserId();
        Optional<StoredNotification> row = notifications.findLatestByUserIdAndOrderId(me, orderId);
        if (row.isPresent()) {
            return NotificationDtos.OrderNotificationResponse.builder()
                    .orderId(orderId)
                    .notification(map(row.get()))
                    .message(null)
                    .build();
        }
        return NotificationDtos.OrderNotificationResponse.builder()
                .orderId(orderId)
                .notification(null)
                .message("No notification is linked to this order for your account.")
                .build();
    }

    public long getUnreadCount() {
        if (security.isAdmin()) return 0L;
        UUID me = security.currentUserId();
        return notifications.countUnreadForUser(me);
    }

    @Transactional
    public void markRead(UUID id) {
        if (security.isAdmin()) {
            log.warn("Mark read denied: administrators cannot use this endpoint notificationId={}", id);
            throw NotificationProblems.adminCannotMarkRead();
        }
        UUID me = security.currentUserId();
        int updated = notifications.markReadForUser(id, me);
        if (updated == 0) {
            throw NotificationProblems.notificationNotFound(id);
        }
        log.info("Notification id={} marked read by userId={}", id, me);
    }

    @Transactional
    public void createFromKafkaTemplate(
            UUID userId, String templateCode, Map<String, String> vars, String sourceEvent, UUID orderId) {
        Optional<StoredTemplate> tplOpt = templates.findByCode(templateCode);
        if (tplOpt.isEmpty()) {
            log.error("Kafka notification skipped: template code {} not found", templateCode);
            return;
        }
        StoredTemplate tpl = tplOpt.get();
        String subject = mergeTemplate(tpl.subjectTemplate(), vars);
        String body = mergeTemplate(tpl.bodyTemplate(), vars);
        persistAndDispatch(userId, tpl.channel(), subject, body, sourceEvent, tpl.id(), orderId);
    }

    @Transactional
    public void persistAndDispatch(
            UUID userId,
            String channel,
            String subject,
            String body,
            String sourceEvent,
            Integer templateId,
            UUID orderId) {
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String ch = channel.trim().toUpperCase();
        StoredNotification row = new StoredNotification(
                id,
                userId,
                orderId,
                ch,
                subject,
                body,
                "PENDING",
                templateId,
                null,
                0,
                null,
                sourceEvent,
                now,
                now);
        notifications.insert(row);
        log.info(
                "Queued notification id={} userId={} channel={} source={}",
                id,
                userId,
                ch,
                sourceEvent);
        dispatchStub(id);
    }

    public void dispatchStub(UUID id) {
        try {
            log.debug("Stub dispatch success notificationId={}", id);
            notifications.updateDispatchResult(id, "SENT", null);
        } catch (Exception e) {
            log.error("Stub dispatch failed notificationId={}", id, e);
            notifications.updateDispatchResult(id, "FAILED", e.getMessage() != null ? e.getMessage() : "dispatch_error");
        }
    }

    private StoredNotification require(UUID id) {
        return notifications.findById(id).orElseThrow(() -> NotificationProblems.notificationNotFound(id));
    }

    private NotificationDtos.PageResponse<NotificationDtos.NotificationResponse> pageOf(
            List<StoredNotification> rows, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return NotificationDtos.PageResponse.<NotificationDtos.NotificationResponse>builder()
                .content(rows.stream().map(this::map).toList())
                .page(page)
                .size(size)
                .totalElements(total)
                .totalPages(totalPages)
                .build();
    }

    private NotificationDtos.NotificationResponse map(StoredNotification n) {
        return NotificationDtos.NotificationResponse.builder()
                .id(n.id())
                .userId(n.userId())
                .orderId(n.orderId())
                .channel(n.channel())
                .subject(n.subject())
                .body(n.body())
                .status(n.status())
                .templateId(n.templateId())
                .errorMessage(n.errorMessage())
                .retryCount(n.retryCount())
                .readAt(n.readAt())
                .sourceEvent(n.sourceEvent())
                .createdAt(n.createdAt())
                .updatedAt(n.updatedAt())
                .build();
    }

    public static String mergeTemplate(String template, Map<String, String> vars) {
        if (template == null) {
            return "";
        }
        String s = template;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            String val = e.getValue() != null ? e.getValue() : "";
            s = s.replace("{{" + e.getKey() + "}}", val);
        }
        return s;
    }

    public static Map<String, String> pricingVars(UUID orderId, BigDecimal price) {
        Map<String, String> m = new HashMap<>();
        // orderId intentionally omitted from template vars — not displayed in consumer-facing copy.
        String formatted = price != null
                ? String.format("%.2f", price.doubleValue())
                : "—";
        m.put("price", formatted);
        return m;
    }

    public static Map<String, String> shipmentVars(UUID shipmentId, UUID orderId, String status) {
        Map<String, String> m = new HashMap<>();
        // Raw UUIDs intentionally omitted from consumer-facing template variables.
        m.put("status", status != null ? status : "");
        m.put("statusLabel", toStatusLabel(status));
        return m;
    }

    /**
     * Converts an internal shipment status code to a readable phrase used in the generic
     * {@code SHIPMENT_UPDATED} fallback template ({{statusLabel}} placeholder).
     */
    private static String toStatusLabel(String status) {
        return switch ((status != null ? status.trim().toUpperCase() : "")) {
            case "ASSIGNED"   -> "courier assigned";
            case "PICKED_UP"  -> "parcel picked up";
            case "IN_TRANSIT" -> "in transit";
            case "DELIVERED"  -> "delivered";
            default           -> status != null ? status.toLowerCase().replace('_', ' ') : "updated";
        };
    }
}
