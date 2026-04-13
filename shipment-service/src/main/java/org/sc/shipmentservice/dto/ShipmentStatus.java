package org.sc.shipmentservice.dto;

public enum ShipmentStatus {
    CREATED,
    ASSIGNED,
    ACCEPTED,
    PICKED_UP,
    IN_TRANSIT,
    DELIVERED,
    CANCELLED,
    FAILED;

    public boolean canTransitionTo(ShipmentStatus next) {
        return switch (this) {
            case CREATED -> next == ASSIGNED || next == FAILED;
            case ASSIGNED -> next == ACCEPTED || next == CANCELLED || next == FAILED;
            case ACCEPTED -> next == PICKED_UP || next == CANCELLED || next == ASSIGNED;
            case PICKED_UP -> next == IN_TRANSIT || next == ACCEPTED;
            case IN_TRANSIT -> next == DELIVERED || next == PICKED_UP;
            case DELIVERED -> false;
            case CANCELLED -> false; // Terminal now, as per user request
            case FAILED -> false;
        };
    }

    public ShipmentStatus getRequiredPreviousState() {
        return switch (this) {
            case ACCEPTED -> ASSIGNED;
            case PICKED_UP -> ACCEPTED;
            case IN_TRANSIT -> PICKED_UP;
            case DELIVERED -> IN_TRANSIT;
            default -> null;
        };
    }
}
