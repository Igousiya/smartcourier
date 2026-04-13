package org.sc.orderservice.error;

import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

/**
 * Canonical {@link ServiceException} builders for the order domain.
 */
public final class OrderProblems {

    private OrderProblems() {
    }

    public static ServiceException orderNotFound(UUID orderId) {
        return new ServiceException(
                "No order exists with the given id.",
                HttpStatus.NOT_FOUND,
                "ORDER_NOT_FOUND",
                List.of("orderId=" + orderId));
    }

    public static ServiceException orderNotFoundOrInaccessible(UUID orderId) {
        return new ServiceException(
                "Order was not found or you do not have access. Administrators see all orders; customers only see their own.",
                HttpStatus.NOT_FOUND,
                "ORDER_NOT_FOUND",
                List.of("orderId=" + orderId));
    }

    public static ServiceException sortInvalidFormat() {
        return new ServiceException(
                "Invalid sort parameter. Use field,direction with a comma, for example createdAt,desc or status,asc.",
                HttpStatus.BAD_REQUEST,
                "ORD_VALIDATION",
                List.of("expectedFormat=field,direction", "example=createdAt,desc"));
    }

    public static ServiceException sortDirectionInvalid() {
        return new ServiceException(
                "Sort direction must be asc or desc (case-insensitive).",
                HttpStatus.BAD_REQUEST,
                "ORD_VALIDATION",
                List.of("allowedDirections=asc,desc"));
    }

    public static ServiceException sortFieldUnsupported(String field) {
        return new ServiceException(
                "Unsupported sort field: " + field + ". Use createdAt, status, or id.",
                HttpStatus.BAD_REQUEST,
                "ORD_VALIDATION",
                List.of("providedField=" + field, "allowed=createdAt,status,id"));
    }

    public static ServiceException orderCannotConfirm(String currentStatus) {
        return new ServiceException(
                "This order cannot be confirmed until it is priced. Current status: " + currentStatus + ". Wait for pricing or refresh the order.",
                HttpStatus.CONFLICT,
                "ORDER_INVALID_STATE",
                List.of("currentStatus=" + currentStatus, "requiredStatus=PRICED"));
    }

    public static ServiceException orderConcurrentUpdate() {
        return new ServiceException(
                "The order was updated by another request. Refresh and try again.",
                HttpStatus.CONFLICT,
                "ORDER_CONCURRENT_UPDATE",
                List.of("hint=Optimistic lock conflict"));
    }

    public static ServiceException orderNotCancellable(String currentStatus) {
        return new ServiceException(
                "This order cannot be cancelled in its current state: " + currentStatus + ".",
                HttpStatus.CONFLICT,
                "ORDER_NOT_CANCELLABLE",
                List.of("currentStatus=" + currentStatus));
    }

    public static ServiceException orderAdminOnly() {
        return new ServiceException(
                "This action is restricted to administrators (e.g. admin order list).",
                HttpStatus.FORBIDDEN,
                "ORDER_ADMIN_ONLY",
                List.of("requiredRole=ADMIN"));
    }

    public static ServiceException customerProfilePending() {
        return new ServiceException(
                "Your customer profile is not ready yet (still syncing from account service). Please retry in a few seconds.",
                HttpStatus.CONFLICT,
                "CUSTOMER_PROFILE_PENDING",
                List.of("hint=Wait for user.created processing"));
    }
}
