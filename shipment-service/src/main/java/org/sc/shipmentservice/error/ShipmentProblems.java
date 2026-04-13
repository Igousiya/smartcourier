package org.sc.shipmentservice.error;

import org.sc.common.error.ServiceException;
import org.sc.shipmentservice.dto.ShipmentStatus;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Canonical {@link ServiceException} builders for shipment/courier domain rules.
 * Messages are written for API clients; {@code details} carry machine-readable hints.
 */
public final class ShipmentProblems {

    private ShipmentProblems() {
    }

    private static String allowedStatusesCsv() {
        return Arrays.stream(ShipmentStatus.values()).map(Enum::name).collect(Collectors.joining(", "));
    }

    public static ServiceException shipmentAdminOnly() {
        return new ServiceException(
                "Only administrators can list or filter all shipments. Couriers should use /shipments/assigned or /shipments/my/history.",
                HttpStatus.FORBIDDEN,
                "SHIPMENT_ADMIN_ONLY",
                List.of("requiredRole=ADMIN"));
    }

    public static ServiceException shipmentForbiddenCaller() {
        return new ServiceException(
                "Your account cannot access this shipments endpoint. Sign in as an administrator or an active courier.",
                HttpStatus.FORBIDDEN,
                "SHIPMENT_ACCESS_DENIED",
                List.of("allowedRoles=ADMIN,COURIER"));
    }

    public static ServiceException cannotViewOtherCourierAssignments(UUID requestedCourierId) {
        return new ServiceException(
                "You can only view assignments for your own courier account. Remove the courierId query parameter or use your courier id.",
                HttpStatus.FORBIDDEN,
                "SHIPMENT_ACCESS_DENIED",
                List.of("courierId=" + requestedCourierId, "reason=NOT_YOUR_COURIER"));
    }

    public static ServiceException shipmentNotVisible(UUID shipmentId) {
        return new ServiceException(
                "Shipment was not found, or you do not have permission to view it. Administrators see all shipments; couriers only see shipments assigned to them.",
                HttpStatus.NOT_FOUND,
                "SHIPMENT_NOT_FOUND",
                List.of("shipmentId=" + shipmentId));
    }

    public static ServiceException shipmentNotFound(UUID shipmentId) {
        return new ServiceException(
                "No shipment exists with the given id.",
                HttpStatus.NOT_FOUND,
                "SHIPMENT_NOT_FOUND",
                List.of("shipmentId=" + shipmentId));
    }

    public static ServiceException notAssignedToCourier(UUID shipmentId) {
        return new ServiceException(
                "This shipment is not assigned to your courier account. You cannot perform this action on it.",
                HttpStatus.FORBIDDEN,
                "SHIPMENT_ACCESS_DENIED",
                List.of("shipmentId=" + shipmentId, "reason=NOT_ASSIGNED_TO_YOU"));
    }

    public static ServiceException invalidStatusFilter(String raw) {
        return new ServiceException(
                "Invalid status filter. Use one of: " + allowedStatusesCsv() + ".",
                HttpStatus.BAD_REQUEST,
                "SHIPMENT_VALIDATION",
                List.of("provided=" + raw, "allowed=" + allowedStatusesCsv()));
    }

    public static ServiceException invalidStateTransition(String message, ShipmentStatus from, ShipmentStatus to) {
        return new ServiceException(
                message,
                HttpStatus.BAD_REQUEST,
                "SHIPMENT_INVALID_TRANSITION",
                List.of("from=" + from.name(), "to=" + to.name()));
    }

    public static ServiceException cannotRewindStatus(ShipmentStatus current) {
        return new ServiceException(
                "Cannot move this shipment to a previous step from status "
                        + current
                        + ". Rewind is only supported after ACCEPTED, PICKED_UP, IN_TRANSIT, or DELIVERED.",
                HttpStatus.BAD_REQUEST,
                "SHIPMENT_INVALID_STATE_TRANSITION",
                List.of("currentStatus=" + current.name()));
    }

    public static ServiceException courierAdminOnly() {
        return new ServiceException(
                "Only administrators can list all couriers.",
                HttpStatus.FORBIDDEN,
                "COURIER_ADMIN_ONLY",
                List.of("requiredRole=ADMIN"));
    }

    public static ServiceException courierRoleRequired() {
        return new ServiceException(
                "This endpoint requires the COURIER role. Your token does not include courier permissions.",
                HttpStatus.FORBIDDEN,
                "COURIER_ROLE_REQUIRED",
                List.of("requiredRole=COURIER"));
    }

    public static ServiceException notRegisteredCourier(UUID userId) {
        return new ServiceException(
                "Your user account is not linked to a courier profile in this system. Contact support if you should be a courier.",
                HttpStatus.FORBIDDEN,
                "NOT_A_COURIER",
                List.of("userId=" + userId));
    }

    public static ServiceException courierNotFound(UUID courierId) {
        return new ServiceException(
                "No courier exists with the given id.",
                HttpStatus.NOT_FOUND,
                "COURIER_NOT_FOUND",
                List.of("courierId=" + courierId));
    }
}
