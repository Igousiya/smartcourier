package org.sc.notificationservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.sc.common.api.ApiSuccessMetadata;
import org.sc.notificationservice.dto.NotificationDtos;
import org.sc.notificationservice.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Validated
@Tag(name = "Notifications", description = "Send, list, look up by order, and mark notifications read.")
public class NotificationController {

    private final NotificationService notificationService;

    @PostMapping("/send")
    @PreAuthorize(
            "hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN') or hasAuthority('SYSTEM') or hasAuthority('ROLE_SYSTEM')")
    @Operation(summary = "Send notification", description = "ADMIN or SYSTEM. Channel EMAIL or SMS; see request schema for size limits.")
    @ApiSuccessMetadata(code = "NOTIFICATION_SENT", message = "")
    public ResponseEntity<NotificationDtos.NotificationResponse> send(
            @Valid @RequestBody NotificationDtos.SendNotificationRequest request) {
        return ResponseEntity.ok(notificationService.send(request));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "List notifications",
            description =
                    "Authenticated. Omit userId to list your own notifications; administrators may omit userId to list all. Optional userId filters by recipient; page ≥ 0, size 1–100.")
    @ApiSuccessMetadata(code = "NOTIFICATION_LISTED", message = "")
    public ResponseEntity<NotificationDtos.PageResponse<NotificationDtos.NotificationResponse>> list(
            @Parameter(description = "Filter by recipient user id (non-admins may only use their own id)") @RequestParam(required = false)
                    UUID userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(notificationService.list(userId, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Get notification by id",
            description =
                    "Returns one notification row. Non-admin callers may only load notifications addressed to them "
                            + "(matching recipient user id). **ADMIN** may load any notification.")
    @ApiSuccessMetadata(code = "NOTIFICATION_GET", message = "")
    public ResponseEntity<NotificationDtos.NotificationResponse> getById(
            @Parameter(description = "Notification id") @PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.getById(id));
    }

    @GetMapping("/for-order/{orderId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "List notifications for an order",
            description =
                    "Returns notifications linked to the given **order** id, ordered by **created_at** descending (newest first). "
                            + "Non-admin callers only see their own notifications for that order; **ADMIN** sees all recipients for the order. "
                            + "Pagination: `page` ≥ 0, `size` 1–100.")
    @ApiSuccessMetadata(code = "NOTIFICATION_LISTED_FOR_ORDER", message = "")
    public ResponseEntity<NotificationDtos.PageResponse<NotificationDtos.NotificationResponse>> listForOrder(
            @Parameter(description = "Order id") @PathVariable UUID orderId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(notificationService.listForOrder(orderId, page, size));
    }

    @PostMapping("/{orderId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(
            summary = "Notification for order",
            description =
                    "Path parameter is an **order** id. Returns your latest notification linked to that order, or a message when none exists.")
    @ApiSuccessMetadata(code = "NOTIFICATION_BY_ORDER", message = "")
    public ResponseEntity<NotificationDtos.OrderNotificationResponse> byOrder(
            @Parameter(description = "Order id") @PathVariable UUID orderId) {
        return ResponseEntity.ok(notificationService.lookupByOrderId(orderId));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Unread notification count", description = "Returns the number of unread notifications for the current user. Always 0 for admins.")
    public ResponseEntity<java.util.Map<String, Long>> unreadCount() {
        return ResponseEntity.ok(java.util.Map.of("count", notificationService.getUnreadCount()));
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark as read", description = "Authenticated user marks notification read (204).")
    public ResponseEntity<Void> markRead(@PathVariable UUID id) {
        notificationService.markRead(id);
        return ResponseEntity.noContent().build();
    }
}
