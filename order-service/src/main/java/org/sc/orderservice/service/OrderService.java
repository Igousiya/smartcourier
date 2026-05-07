package org.sc.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.SortField;
import org.jooq.impl.DSL;
import org.sc.common.error.AuthContextProblems;
import org.sc.orderservice.dto.Events;
import org.sc.orderservice.dto.OrderRequest;
import org.sc.orderservice.dto.OrderResponse;
import org.sc.orderservice.dto.OrderStatusResponse;
import org.sc.orderservice.error.OrderProblems;
import org.sc.orderservice.jooq.tables.records.OrdersRecord;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.sc.orderservice.jooq.Tables.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private static final String ADMIN_AUTHORITY = "ADMIN";

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;
    private final CustomerService customerService;
    private final CustomerSyncCoordinator customerSyncCoordinator;
    private final PricingSyncCoordinator pricingSyncCoordinator;
    private final OrderTransactionalHelper orderTransactionalHelper;

    /**
     * Creates an order and waits up to 15 s for the pricing.calculated Kafka event
     * before returning. This works because saveOrderAndOutbox() commits its own
     * transaction before this method registers the pricing waiter — allowing the
     * outbox publisher to immediately pick up and forward the order.created event.
     */
    public OrderResponse createOrder(OrderRequest request) {
        UUID customerId = resolveCustomerId();

        ensureCustomerSynced(customerId);

        // Commit order + outbox in a dedicated transaction so the outbox publisher
        // can see the row right away (before we start blocking on the price).
        UUID orderId = orderTransactionalHelper.saveOrderAndOutbox(customerId, request);

        // Register the waiter AFTER commit so we don't miss a very fast signal.
        CompletableFuture<Void> pricingWaiter = pricingSyncCoordinator.waitForPricing(orderId);
        try {
            pricingWaiter.get(15, TimeUnit.SECONDS);
            log.info("Price received for order {}", orderId);
        } catch (TimeoutException e) {
            pricingSyncCoordinator.cancelWaiter(orderId);
            log.warn("Pricing not received within 15 s for order {} — returning NEW status", orderId);
        } catch (Exception e) {
            pricingSyncCoordinator.cancelWaiter(orderId);
            log.warn("Pricing wait interrupted for order {}: {}", orderId, e.toString());
            log.debug("Pricing wait interrupted", e);
        }

        // Re-fetch from DB: if pricing arrived the order will be PRICED with a price;
        // if it timed out it will still be NEW (client can poll GET /orders/{id}).
        return getOrder(orderId);
    }

    public OrderResponse getOrder(UUID id) {
        // Admin and couriers can read any order by id.
        // Couriers need access to the order linked to their assigned shipment
        // in order to display route addresses, weight, and fee estimates.
        if (isAdmin() || isCourier()) {
            OrdersRecord record = dsl.selectFrom(ORDERS)
                    .where(ORDERS.ID.eq(id))
                    .fetchOne();
            return record != null ? mapToResponse(record) : null;
        }
        // Customers: own orders only
        UUID customerId = resolveCustomerId();
        OrdersRecord record = dsl.selectFrom(ORDERS)
                .where(ORDERS.ID.eq(id))
                .and(ORDERS.CUSTOMER_ID.eq(customerId))
                .fetchOne();
        return record != null ? mapToResponse(record) : null;
    }

    /**
     * Returns current status for an order. Customer: own orders only; admin: any order.
     */
    public OrderStatusResponse getOrderStatus(UUID id) {
        if (isAdmin() || isCourier()) {
            var rec = dsl.select(ORDERS.ID, ORDERS.STATUS)
                    .from(ORDERS)
                    .where(ORDERS.ID.eq(id))
                    .fetchOne();
            if (rec == null) return null;
            return OrderStatusResponse.builder()
                    .orderId(rec.get(ORDERS.ID))
                    .status(rec.get(ORDERS.STATUS))
                    .build();
        }
        UUID customerId = resolveCustomerId();
        var rec = dsl.select(ORDERS.ID, ORDERS.STATUS)
                .from(ORDERS)
                .where(ORDERS.ID.eq(id))
                .and(ORDERS.CUSTOMER_ID.eq(customerId))
                .fetchOne();
        if (rec == null) return null;
        return OrderStatusResponse.builder()
                .orderId(rec.get(ORDERS.ID))
                .status(rec.get(ORDERS.STATUS))
                .build();
    }

    /**
     * Lists the authenticated customer's orders. Optional {@code status} filter (stored uppercase).
     * Exposed at {@code GET /api/v1/orders/me}; not for ADMIN accounts (they use {@link #listOrdersForAdmin}).
     */
    public List<OrderResponse> listMyOrders(int page, int size, String sort, String status) {
        SortField<?> orderBy = resolveOrderSort(sort);
        int safeSize = Math.min(Math.max(1, size), 100);
        Condition cond = ORDERS.CUSTOMER_ID.eq(resolveCustomerId());
        if (status != null && !status.isBlank()) {
            cond = cond.and(ORDERS.STATUS.eq(status.trim().toUpperCase()));
        }
        return dsl.selectFrom(ORDERS)
                .where(cond)
                .orderBy(orderBy)
                .limit(safeSize)
                .offset((long) page * safeSize)
                .fetch()
                .map(this::mapToResponse);
    }

    /**
     * Lists orders for any customer when {@code userId} is set; otherwise all customers.
     * Optional {@code status} filter. ADMIN only.
     */
    public List<OrderResponse> listOrdersForAdmin(int page, int size, String sort, String status, UUID userId) {
        if (!isAdmin()) {
            log.warn("Non-admin attempted admin order list");
            throw OrderProblems.orderAdminOnly();
        }
        SortField<?> orderBy = resolveOrderSort(sort);
        int safeSize = Math.min(Math.max(1, size), 100);
        Condition cond = DSL.trueCondition();
        if (userId != null) {
            cond = cond.and(ORDERS.CUSTOMER_ID.eq(userId));
        }
        if (status != null && !status.isBlank()) {
            cond = cond.and(ORDERS.STATUS.eq(status.trim().toUpperCase()));
        }
        return dsl.selectFrom(ORDERS)
                .where(cond)
                .orderBy(orderBy)
                .limit(safeSize)
                .offset((long) page * safeSize)
                .fetch()
                .map(this::mapToResponse);
    }

    private SortField<?> resolveOrderSort(String sort) {
        String[] parts = sort.split(",");
        if (parts.length != 2) {
            throw OrderProblems.sortInvalidFormat();
        }
        String field = parts[0].trim();
        String dir = parts[1].trim();
        if (!dir.equalsIgnoreCase("asc") && !dir.equalsIgnoreCase("desc")) {
            throw OrderProblems.sortDirectionInvalid();
        }
        boolean asc = dir.equalsIgnoreCase("asc");
        return switch (field.toLowerCase()) {
            case "createdat" -> asc ? ORDERS.CREATED_AT.asc() : ORDERS.CREATED_AT.desc();
            case "status" -> asc ? ORDERS.STATUS.asc() : ORDERS.STATUS.desc();
            case "id" -> asc ? ORDERS.ID.asc() : ORDERS.ID.desc();
            default -> throw OrderProblems.sortFieldUnsupported(field);
        };
    }

    @Transactional
    public OrderResponse confirmOrder(UUID orderId) {
        OrdersRecord order = dsl.selectFrom(ORDERS)
                .where(ORDERS.ID.eq(orderId))
                .fetchOne();

        if (order == null) {
            log.debug("Confirm: order not found orderId={}", orderId);
            throw OrderProblems.orderNotFound(orderId);
        }
        assertCustomerOwnsOrderOrAdmin(order);

        if (!"PRICED".equals(order.getStatus())) {
            log.warn("Confirm rejected: orderId={} status={}", orderId, order.getStatus());
            throw OrderProblems.orderCannotConfirm(order.getStatus());
        }

        int updated = dsl.update(ORDERS)
                .set(ORDERS.STATUS, "CONFIRMED")
                .set(ORDERS.VERSION, order.getVersion() + 1)
                .where(ORDERS.ID.eq(orderId))
                .and(ORDERS.VERSION.eq(order.getVersion()))
                .execute();

        if (updated == 0) {
            throw OrderProblems.orderConcurrentUpdate();
        }

        // Write order.confirmed to outbox — failure rolls back the whole transaction.
        Events.OrderConfirmed event = Events.OrderConfirmed.builder()
                .version("v1")
                .eventId(UUID.randomUUID())
                .eventType("order.confirmed")
                .occurredAt(OffsetDateTime.now())
                .orderId(orderId)
                .customerId(order.getCustomerId())
                .build();

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize order.confirmed outbox payload", e);
        }
        OrdersOutboxInsert.insert(
                dsl,
                event.getEventId(),
                orderId,
                event.getEventType(),
                payloadJson,
                OffsetDateTime.now());

        log.info("Confirmed order {}", orderId);
        order.setStatus("CONFIRMED");
        return mapToResponse(order);
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId) {
        OrdersRecord order = dsl.selectFrom(ORDERS)
                .where(ORDERS.ID.eq(orderId))
                .fetchOne();
        if (order == null) {
            log.debug("Cancel: order not found orderId={}", orderId);
            throw OrderProblems.orderNotFound(orderId);
        }
        assertCustomerOwnsOrderOrAdmin(order);

        String st = order.getStatus();
        if ("CANCELLED".equals(st) || "SHIPPED".equals(st) || "DELIVERED".equals(st)) {
            log.warn("Cancel rejected: orderId={} status={}", orderId, st);
            throw OrderProblems.orderNotCancellable(st);
        }

        int updated = dsl.update(ORDERS)
                .set(ORDERS.STATUS, "CANCELLED")
                .set(ORDERS.VERSION, order.getVersion() + 1)
                .where(ORDERS.ID.eq(orderId))
                .and(ORDERS.VERSION.eq(order.getVersion()))
                .execute();

        if (updated == 0) {
            throw OrderProblems.orderConcurrentUpdate();
        }

        log.info("Cancelled order {}", orderId);
        order.setStatus("CANCELLED");
        return mapToResponse(order);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> ADMIN_AUTHORITY.equals(a) || ("ROLE_" + ADMIN_AUTHORITY).equals(a));
    }

    /**
     * Returns true when the caller holds the COURIER role.
     * Couriers need read access to orders linked to their assigned shipments
     * (e.g. to display order price and route details in their dashboard).
     */
    private boolean isCourier() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> "COURIER".equals(a) || "ROLE_COURIER".equals(a));
    }

    private void assertCustomerOwnsOrderOrAdmin(OrdersRecord order) {
        if (isAdmin()) {
            return;
        }
        UUID customerId = resolveCustomerId();
        if (!order.getCustomerId().equals(customerId)) {
            log.warn(
                    "Order access denied: orderId={} actingCustomerId={} orderCustomerId={}",
                    order.getId(),
                    customerId,
                    order.getCustomerId());
            throw OrderProblems.orderNotFoundOrInaccessible(order.getId());
        }
    }

    private UUID resolveCustomerId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            log.warn("resolveCustomerId: missing or unauthenticated context");
            throw AuthContextProblems.notAuthenticated();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof String s) {
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException ex) {
                log.warn("JWT subject is not a valid UUID string");
                throw AuthContextProblems.unexpectedPrincipal("principalValue=" + s);
            }
        }
        log.error(
                "Security principal is not a string (expected JWT sub as UUID); type={}",
                principal == null ? "null" : principal.getClass().getName());
        throw AuthContextProblems.unexpectedPrincipal(
                "principalType=" + (principal == null ? "null" : principal.getClass().getName()));
    }

    private void ensureCustomerSynced(UUID customerId) {
        if (customerService.customerExists(customerId)) {
            return;
        }
        CompletableFuture<Void> waiter = customerSyncCoordinator.waitForCustomer(customerId);
        // Double-check after registering the waiter (avoids a lost signal).
        if (customerService.customerExists(customerId)) {
            customerSyncCoordinator.cancelWaiter(customerId);
            return;
        }
        try {
            waiter.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            customerSyncCoordinator.cancelWaiter(customerId);
            log.warn(
                    "Customer profile wait timed out or failed for customerId={}: {}",
                    customerId,
                    e.toString());
            log.debug("Customer profile wait failure", e);
            throw OrderProblems.customerProfilePending();
        }
        if (!customerService.customerExists(customerId)) {
            log.warn("Customer profile still missing after wait customerId={}", customerId);
            throw OrderProblems.customerProfilePending();
        }
    }

    private OrderResponse mapToResponse(OrdersRecord record) {
        BigDecimal price = null;
        if (record.getPriceMinor() != null) {
            price = BigDecimal.valueOf(record.getPriceMinor()).divide(BigDecimal.valueOf(100));
        }
        return OrderResponse.builder()
                .id(record.getId())
                .customerId(record.getCustomerId())
                .senderName(record.getSenderName())
                .senderPhone(record.getSenderPhone())
                .pickupAddress(record.getPickupAddress())
                .pickupPincode(record.getPickupPincode())
                .receiverName(record.getReceiverName())
                .receiverPhone(record.getReceiverPhone())
                .dropoffAddress(record.getDropoffAddress())
                .dropoffPincode(record.getDropoffPincode())
                .weightKg(record.getWeightKg())
                .status(record.getStatus())
                .price(price)
                .currency(record.getCurrency())
                .createdAt(record.getCreatedAt())
                .build();
    }
}
