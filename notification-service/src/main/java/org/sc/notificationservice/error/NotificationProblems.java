package org.sc.notificationservice.error;

import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Domain {@link ServiceException} builders for notification APIs.
 */
public final class NotificationProblems {

    private NotificationProblems() {
    }

    public static ServiceException sendForbidden() {
        return new ServiceException(
                "Only administrators or system callers can send notifications through this API.",
                HttpStatus.FORBIDDEN,
                "NOTIFICATION_SEND_FORBIDDEN",
                List.of("allowedRoles=ADMIN,SYSTEM"));
    }

    public static ServiceException listOtherUserForbidden(UUID requestedUserId) {
        return new ServiceException(
                "You can only list notifications for your own user id.",
                HttpStatus.FORBIDDEN,
                "NOTIFICATION_ACCESS_DENIED",
                List.of("userId=" + requestedUserId, "reason=NOT_YOUR_USER"));
    }

    public static ServiceException adminCannotMarkRead() {
        return new ServiceException(
                "Administrators cannot mark notifications as read through this endpoint.",
                HttpStatus.FORBIDDEN,
                "NOTIFICATION_READ_FORBIDDEN",
                List.of("reason=ADMIN_NOT_ALLOWED"));
    }

    public static ServiceException templateAdminOnly() {
        return new ServiceException(
                "Notification templates can only be managed by administrators.",
                HttpStatus.FORBIDDEN,
                "NOTIFICATION_TEMPLATE_FORBIDDEN",
                List.of("requiredRole=ADMIN"));
    }

    public static ServiceException notificationNotFound(UUID id) {
        return new ServiceException(
                "No notification exists with the given id, or you cannot access it.",
                HttpStatus.NOT_FOUND,
                "NOTIFICATION_NOT_FOUND",
                List.of("notificationId=" + id));
    }

    public static ServiceException templateNotFound(int id) {
        return new ServiceException(
                "No notification template exists with the given id.",
                HttpStatus.NOT_FOUND,
                "NOTIFICATION_TEMPLATE_NOT_FOUND",
                List.of("templateId=" + id));
    }

    public static ServiceException templateCodeConflict(String code) {
        return new ServiceException(
                "A template with this code already exists.",
                HttpStatus.CONFLICT,
                "NOTIFICATION_TEMPLATE_DUPLICATE",
                List.of("code=" + code));
    }
}
