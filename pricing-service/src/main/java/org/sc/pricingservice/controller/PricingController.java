package org.sc.pricingservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.sc.pricingservice.dto.CreateTariffRequest;
import org.sc.pricingservice.dto.OrderPricingResponse;
import org.sc.pricingservice.dto.TariffResponse;
import org.sc.pricingservice.service.OrderPricingService;
import org.sc.pricingservice.service.TariffService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/pricing")
@RequiredArgsConstructor
@Tag(name = "Pricing", description = "Tariffs (admin) and order pricing lookup.")
public class PricingController {

    private final TariffService tariffService;
    private final OrderPricingService orderPricingService;

    @GetMapping("/tariffs")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "List tariffs", description = "ADMIN only.")
    public ResponseEntity<List<TariffResponse>> listTariffs() {
        return ResponseEntity.ok(tariffService.listAllTariffs());
    }

    @GetMapping("/tariffs/{id}")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Get tariff by id", description = "ADMIN only.")
    public ResponseEntity<TariffResponse> getTariff(@PathVariable int id) {
        return ResponseEntity.ok(tariffService.getTariffById(id));
    }

    @PostMapping("/tariffs")
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(summary = "Create tariff", description = "ADMIN. Amounts in minor units; see CreateTariffRequest schema.")
    public ResponseEntity<TariffResponse> createTariff(
            @Valid @RequestBody CreateTariffRequest body) {
        return ResponseEntity.ok(tariffService.createTariff(body));
    }

    @GetMapping("/orders/{orderId}")
    @Operation(summary = "Get pricing for order", description = "Returns calculated pricing for the given order id.")
    public ResponseEntity<OrderPricingResponse> getOrderPricing(@PathVariable UUID orderId) {
        return ResponseEntity.ok(orderPricingService.getPricingForOrder(orderId));
    }
}
