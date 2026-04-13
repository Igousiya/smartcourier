package org.sc.shipmentservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.sc.shipmentservice.dto.ShipmentDtos;
import org.sc.shipmentservice.service.CourierService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/couriers")
@RequiredArgsConstructor
@Validated
@Tag(name = "Couriers", description = "Courier registry (admin) and courier self profile.")
public class CourierController {

    private final CourierService courierService;

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "List couriers (admin)", description = "Paginated courier directory.")
    public ResponseEntity<ShipmentDtos.PageResponse<ShipmentDtos.CourierResponse>> listCouriers(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(courierService.listCouriers(page, size));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAuthority('COURIER') or hasAuthority('ROLE_COURIER')")
    @Operation(summary = "My courier profile", description = "JWT user must have COURIER role and a courier row.")
    public ResponseEntity<ShipmentDtos.CourierResponse> getMyProfile() {
        return ResponseEntity.ok(courierService.getMyCourierProfile());
    }
}
