package org.sc.orderservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.sc.common.api.ApiSuccessMetadata;
import org.sc.orderservice.dto.OrderConfirmResponse;
import org.sc.orderservice.dto.OrderRequest;
import org.sc.orderservice.dto.OrderResponse;
import org.sc.orderservice.dto.OrderStatusResponse;
import org.sc.orderservice.error.OrderProblems;
import org.sc.orderservice.service.OrderService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Validated
@Tag(name = "Orders", description = "Create, read, list (customer / admin), status read, confirm, and cancel.")
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @Operation(summary = "Create order", description = "Authenticated customer; pricing applied asynchronously (response may wait).")
    public ResponseEntity<OrderResponse> createOrder(@Valid @RequestBody OrderRequest request) {
        return ResponseEntity.ok(orderService.createOrder(request));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated() and !(hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN'))")
    @Operation(
            summary = "List my orders (customer)",
            description = "Orders for the JWT subject (customer). Optional `status` filter (matches stored uppercase). "
                    + "Pagination: page ≥ 0, size 1–100. Not available for ADMIN users — use the admin list endpoint.")
    public ResponseEntity<List<OrderResponse>> listMyOrders(
            @Parameter(description = "Zero-based page") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size 1–100") @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Order status filter (e.g. NEW, PRICED)") @RequestParam(required = false) String status,
            @Parameter(description = "Sort, max 64 chars") @RequestParam(defaultValue = "createdAt,desc") @Size(max = 64) String sort) {
        return ResponseEntity.ok(orderService.listMyOrders(page, size, sort, status));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN') or hasAuthority('ROLE_ADMIN')")
    @Operation(
            summary = "List orders (admin)",
            description = "Filter by optional `status` and `userId` (customer id). Omit `userId` to list across customers. "
                    + "Pagination: page ≥ 0, size 1–100.")
    public ResponseEntity<List<OrderResponse>> listOrdersForAdmin(
            @Parameter(description = "Zero-based page") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size 1–100") @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Order status filter") @RequestParam(required = false) String status,
            @Parameter(description = "Customer user id filter") @RequestParam(required = false) UUID userId,
            @Parameter(description = "Sort, max 64 chars") @RequestParam(defaultValue = "createdAt,desc") @Size(max = 64) String sort) {
        return ResponseEntity.ok(orderService.listOrdersForAdmin(page, size, sort, status, userId));
    }

    @GetMapping("/{id}/status")
    @Operation(
            summary = "Get order status",
            description = "Read-only current status. Customer: only their orders; admin: any order. "
                    + "For full order details use GET /api/v1/orders/{id}.")
    public ResponseEntity<OrderStatusResponse> getOrderStatus(@PathVariable UUID id) {
        OrderStatusResponse response = orderService.getOrderStatus(id);
        if (response == null) {
            throw OrderProblems.orderNotFoundOrInaccessible(id);
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order by id", description = "404/problem if missing or not visible to caller.")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable UUID id) {
        OrderResponse response = orderService.getOrder(id);
        if (response == null) {
            throw OrderProblems.orderNotFoundOrInaccessible(id);
        }
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/confirm")
    @Operation(
            summary = "Confirm order",
            description =
                    "Customer confirms a priced order. Response `data` contains `orderId` and notification pipeline summary; full order row can be fetched with GET /api/v1/orders/{id}.")
    @ApiSuccessMetadata(code = "ORDER_CONFIRMED", message = "Order confirmed successfully")
    public ResponseEntity<OrderConfirmResponse> confirmOrder(@PathVariable UUID id) {
        OrderResponse order = orderService.confirmOrder(id);
        return ResponseEntity.ok(
                new OrderConfirmResponse(
                        order.getId(),
                        new OrderConfirmResponse.NotificationAck(null, "EMAIL", "QUEUED")));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel order", description = "Cancels when business rules allow.")
    public ResponseEntity<OrderResponse> cancelOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.cancelOrder(id));
    }
}
