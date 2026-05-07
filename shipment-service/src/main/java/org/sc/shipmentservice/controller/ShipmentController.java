package org.sc.shipmentservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.sc.shipmentservice.dto.ShipmentDtos;
import org.sc.shipmentservice.service.ShipmentService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipments")
@RequiredArgsConstructor
@Validated
@Tag(name = "Shipments", description = "Admin shipment search; courier assigned list, history, detail, and state transitions.")
public class ShipmentController {

    private final ShipmentService shipmentService;

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(
            summary = "Search shipments (admin)",
            description =
                    "Paginated admin search. Filters: status, courierId, orderId, shipmentId, createdAfter/createdBefore, assignedAfter/assignedBefore (ISO-8601).")
    public ResponseEntity<ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse>> listShipments(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Shipment status filter") @RequestParam(required = false) String status,
            @Parameter(description = "Courier id filter") @RequestParam(required = false) UUID courierId,
            @Parameter(description = "Order id filter") @RequestParam(required = false) UUID orderId,
            @Parameter(description = "Exact shipment id") @RequestParam(required = false) UUID shipmentId,
            @Parameter(description = "Created at lower bound (inclusive)") @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    OffsetDateTime createdAfter,
            @Parameter(description = "Created at upper bound (inclusive)") @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    OffsetDateTime createdBefore,
            @Parameter(description = "Assigned at lower bound (inclusive); rows with null assigned_at are excluded")
                    @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    OffsetDateTime assignedAfter,
            @Parameter(description = "Assigned at upper bound (inclusive)") @RequestParam(required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    OffsetDateTime assignedBefore) {
        return ResponseEntity.ok(shipmentService.searchShipmentsAdmin(
                page,
                size,
                status,
                courierId,
                orderId,
                shipmentId,
                createdAfter,
                createdBefore,
                assignedAfter,
                assignedBefore));
    }

    @GetMapping("/assigned")
    @PreAuthorize(
            "hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN') or hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(
            summary = "Assigned shipments",
            description =
                    "Courier: active assignments for the logged-in courier. Admin: all active assignments, optional courierId filter.")
    public ResponseEntity<List<ShipmentDtos.ShipmentResponse>> getAssignedShipments(
            @RequestParam(required = false) UUID courierId) {
        return ResponseEntity.ok(shipmentService.getAssignedShipments(courierId));
    }

    @GetMapping("/my/history")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "My shipment history (courier)", description = "Courier JWT; optional status filter and sort (createdAt,desc | createdAt,asc).")
    public ResponseEntity<ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse>> myShipmentHistory(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        return ResponseEntity.ok(shipmentService.listMyShipmentHistory(page, size, status, sort));
    }

    @GetMapping("/{id}")
    @PreAuthorize(
            "hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN') or hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(
            summary = "Get shipment by id",
            description = "Admin: any shipment. Courier: only shipments assigned to their courier account.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> getShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.getShipmentById(id));
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Accept shipment", description = "Assigned courier only; accepts the assignment.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> acceptShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.acceptShipment(id));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Cancel shipment", description = "Assigned courier only; cancels when allowed by state machine.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> cancelShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.cancelShipment(id));
    }

    @PostMapping("/{id}/pickup")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Mark picked up", description = "Assigned courier only.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> pickupShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.pickupShipment(id));
    }

    @PostMapping("/{id}/transit")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Mark in transit", description = "Assigned courier only.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> transitShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.transitShipment(id));
    }

    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Mark delivered", description = "Assigned courier only; terminal success when rules allow.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> deliverShipment(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.deliverShipment(id));
    }

    @PostMapping("/{id}/back")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "Step back one state", description = "Assigned courier only; reverts one step when supported.")
    public ResponseEntity<ShipmentDtos.ShipmentResponse> backToPreviousState(@PathVariable UUID id) {
        return ResponseEntity.ok(shipmentService.backToPreviousState(id));
    }
}
