package org.sc.orderservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.RowCountQuery;
import org.jooq.RecordMapper;
import org.jooq.Result;
import org.jooq.SelectConditionStep;
import org.jooq.SelectJoinStep;
import org.jooq.SelectLimitPercentStep;
import org.jooq.SelectOffsetStep;
import org.jooq.SelectSeekStep1;
import org.jooq.SortField;
import org.jooq.UpdateConditionStep;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.stubbing.Answer;
import org.sc.common.error.ServiceException;
import org.sc.orderservice.dto.OrderRequest;
import org.sc.orderservice.dto.OrderResponse;
import org.sc.orderservice.jooq.tables.records.OrdersRecord;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.sc.orderservice.jooq.Tables.ORDERS;

/**
 * Pure unit tests for {@link OrderService} (JUnit 5 + Mockito, no Spring context).
 * <p>
 * Brief test map:
 * <ul>
 *   <li>{@code createOrder}: happy path with pricing signal, pricing timeout, generic wait failure, customer sync paths</li>
 *   <li>{@code getOrder}: found / wrong customer (null) / security principal issues</li>
 *   <li>{@code listMyOrders} / {@code listOrdersForAdmin}: sort validation, filters, admin size clamp</li>
 *   <li>{@code confirmOrder}: not found, wrong status, wrong customer, optimistic lock, success + outbox</li>
 *   <li>{@code cancelOrder}: access + state rules</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressWarnings({"unchecked", "rawtypes"})
class OrderServiceTest {

    @Mock
    private DSLContext dsl;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private CustomerService customerService;

    @Mock
    private CustomerSyncCoordinator customerSyncCoordinator;

    @Mock
    private PricingSyncCoordinator pricingSyncCoordinator;

    @Mock
    private OrderTransactionalHelper orderTransactionalHelper;

    @InjectMocks
    private OrderService orderService;

    private final UUID customerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID orderId = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @BeforeEach
    void bindSecurityContext() {
        bindCustomerContext();
    }

    private void bindCustomerContext() {
        Authentication auth = new UsernamePasswordAuthenticationToken(customerId.toString(), null, List.of());
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    private void bindAdminContext() {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                customerId.toString(), null, List.of(new SimpleGrantedAuthority("ADMIN")));
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private void setInvalidPrincipal(Object principal) {
        Authentication auth = mock(Authentication.class);
        lenient().when(auth.getPrincipal()).thenReturn(principal);
        lenient().when(auth.isAuthenticated()).thenReturn(true);
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    private OrderRequest sampleRequest() {
        OrderRequest r = new OrderRequest();
        r.setSenderName("Ravi Kumar");
        r.setSenderPhone("+91 98765 43210");
        r.setPickupAddress("A");
        r.setPickupPincode("560001");
        r.setReceiverName("Priya Sharma");
        r.setReceiverPhone("+91 98111 22333");
        r.setDropoffAddress("B");
        r.setDropoffPincode("110009");
        r.setWeightKg(BigDecimal.ONE);
        return r;
    }

    private OrdersRecord mockOrderRecord(UUID id, UUID custId, String status, int version, Long priceMinor) {
        OrdersRecord rec = mock(OrdersRecord.class);
        when(rec.getId()).thenReturn(id);
        when(rec.getCustomerId()).thenReturn(custId);
        when(rec.getSenderName()).thenReturn("Ravi Kumar");
        when(rec.getSenderPhone()).thenReturn("+91 98765 43210");
        when(rec.getPickupAddress()).thenReturn("pick");
        when(rec.getPickupPincode()).thenReturn("560001");
        when(rec.getReceiverName()).thenReturn("Priya Sharma");
        when(rec.getReceiverPhone()).thenReturn("+91 98111 22333");
        when(rec.getDropoffAddress()).thenReturn("drop");
        when(rec.getDropoffPincode()).thenReturn("110009");
        when(rec.getWeightKg()).thenReturn(BigDecimal.ONE);
        when(rec.getStatus()).thenReturn(status);
        when(rec.getVersion()).thenReturn(version);
        when(rec.getPriceMinor()).thenReturn(priceMinor);
        when(rec.getCurrency()).thenReturn("USD");
        when(rec.getCreatedAt()).thenReturn(OffsetDateTime.now());
        return rec;
    }

    /** {@code selectFrom(ORDERS).where(...).and(...).fetchOne()} */
    private void stubFetchOrderByIdAndCustomer(OrdersRecord recordOrNull) {
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep afterWhere = mock(SelectConditionStep.class);
        SelectConditionStep afterAnd = mock(SelectConditionStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(ORDERS);
        Mockito.doReturn(afterWhere).when(from).where(any(Condition.class));
        Mockito.doReturn(afterAnd).when(afterWhere).and(any(Condition.class));
        when(afterAnd.fetchOne()).thenReturn(recordOrNull);
    }

    private UpdateConditionStep stubOrdersUpdateExecute(int rows) {
        UpdateConditionStep afterAnd = mock(UpdateConditionStep.class);
        when(afterAnd.execute()).thenReturn(rows);
        UpdateConditionStep afterWhere = mock(UpdateConditionStep.class);
        when(afterWhere.and(any(Condition.class))).thenReturn(afterAnd);
        UpdateSetMoreStep[] more = new UpdateSetMoreStep[1];
        more[0] = mock(UpdateSetMoreStep.class, (Answer<Object>) inv -> {
            String n = inv.getMethod().getName();
            if ("set".equals(n)) {
                return more[0];
            }
            if ("where".equals(n)) {
                return afterWhere;
            }
            return Answers.RETURNS_DEFAULTS.answer(inv);
        });
        UpdateSetFirstStep first = mock(UpdateSetFirstStep.class, (Answer<Object>) inv -> {
            if ("set".equals(inv.getMethod().getName())) {
                return more[0];
            }
            return Answers.RETURNS_DEFAULTS.answer(inv);
        });
        Mockito.doReturn(first).when(dsl).update(ORDERS);
        return afterAnd;
    }

    /** @return {@code orderBy} step for {@code verify(…).limit(n)} */
    private SelectSeekStep1 stubListOrdersFetch(List<OrdersRecord> rows) {
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        SelectSeekStep1 seek1 = mock(SelectSeekStep1.class);
        SelectLimitPercentStep limitPct = mock(SelectLimitPercentStep.class);
        SelectOffsetStep offset = mock(SelectOffsetStep.class);
        Result<OrdersRecord> result = mock(Result.class);
        Mockito.doReturn(from).when(dsl).selectFrom(ORDERS);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        Mockito.doReturn(seek1).when(cond).orderBy(any(SortField.class));
        Mockito.doReturn(limitPct).when(seek1).limit(anyInt());
        Mockito.doReturn(offset).when(limitPct).offset(anyLong());
        when(offset.fetch()).thenReturn(result);
        when(result.map(any(RecordMapper.class))).thenAnswer(inv -> {
            RecordMapper<OrdersRecord, OrderResponse> m = inv.getArgument(0);
            return rows.stream().map(m::map).toList();
        });
        return seek1;
    }

    /** Stub {@link OrdersOutboxInsert} JDBC insert ({@code dsl.query(sql, ...).execute()}). */
    private void stubOrdersOutboxJdbcInsertExecute() {
        RowCountQuery q = mock(RowCountQuery.class);
        when(q.execute()).thenReturn(1);
        // query(String sql, Object... bindings) — match varargs as a single Object[] for Mockito
        when(dsl.query(any(String.class), any(Object[].class))).thenReturn(q);
    }

    /** {@code selectFrom(ORDERS).where(ID…).fetchOne()} — confirm/cancel/status/admin getOrder */
    private void stubSelectOrderById(OrdersRecord recordOrNull) {
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(ORDERS);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        when(cond.fetchOne()).thenReturn(recordOrNull);
    }

    @Nested
    @DisplayName("createOrder")
    class CreateOrder {

        @Test
        @DisplayName("Happy path: customer exists, pricing completes, returns mapped order")
        void given_customerReadyAndPricingCompletes_when_createOrder_then_returnsOrder() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(true);
            when(orderTransactionalHelper.saveOrderAndOutbox(eq(customerId), any(OrderRequest.class)))
                    .thenReturn(orderId);
            CompletableFuture<Void> pricingDone = CompletableFuture.completedFuture(null);
            when(pricingSyncCoordinator.waitForPricing(orderId)).thenReturn(pricingDone);

            OrdersRecord fetched = mockOrderRecord(orderId, customerId, "PRICED", 0, 999L);
            stubFetchOrderByIdAndCustomer(fetched);

            OrderResponse resp = orderService.createOrder(sampleRequest());

            assertThat(resp.getId()).isEqualTo(orderId);
            assertThat(resp.getStatus()).isEqualTo("PRICED");
            assertThat(resp.getPrice()).isEqualByComparingTo(new BigDecimal("9.99"));
            verify(pricingSyncCoordinator, never()).cancelWaiter(orderId);
        }

        @Test
        @DisplayName("Customer missing then appears before wait — cancels waiter and proceeds")
        void given_customerAppearsOnDoubleCheck_when_createOrder_then_noWaitGet() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(false, true);
            when(customerSyncCoordinator.waitForCustomer(customerId)).thenReturn(new CompletableFuture<>());
            when(orderTransactionalHelper.saveOrderAndOutbox(eq(customerId), any())).thenReturn(orderId);
            when(pricingSyncCoordinator.waitForPricing(orderId)).thenReturn(CompletableFuture.completedFuture(null));
            stubFetchOrderByIdAndCustomer(mockOrderRecord(orderId, customerId, "NEW", 0, null));

            orderService.createOrder(sampleRequest());

            verify(customerSyncCoordinator).cancelWaiter(customerId);
            verify(customerSyncCoordinator).waitForCustomer(customerId);
        }

        @Test
        @DisplayName("Customer wait times out — CUSTOMER_PROFILE_PENDING")
        void given_customerWaitTimeout_when_createOrder_then_conflict() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(false, false);
            CompletableFuture<Void> fut = CompletableFuture.failedFuture(new TimeoutException());
            when(customerSyncCoordinator.waitForCustomer(customerId)).thenReturn(fut);

            assertThatThrownBy(() -> orderService.createOrder(sampleRequest()))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "CUSTOMER_PROFILE_PENDING")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);

            verify(customerSyncCoordinator).cancelWaiter(customerId);
            verify(orderTransactionalHelper, never()).saveOrderAndOutbox(any(), any());
        }

        @Test
        @DisplayName("Customer wait throws ExecutionException — treated as failure, cancel waiter")
        void given_customerWaitFails_when_createOrder_then_conflict() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(false, false);
            CompletableFuture<Void> fut = CompletableFuture.failedFuture(new RuntimeException("kafka"));
            when(customerSyncCoordinator.waitForCustomer(customerId)).thenReturn(fut);

            assertThatThrownBy(() -> orderService.createOrder(sampleRequest()))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "CUSTOMER_PROFILE_PENDING");

            verify(customerSyncCoordinator).cancelWaiter(customerId);
        }

        @Test
        @DisplayName("After wait customer still missing — CUSTOMER_PROFILE_PENDING")
        void given_customerStillMissingAfterWait_when_createOrder_then_conflict() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(false, false, false);
            when(customerSyncCoordinator.waitForCustomer(customerId))
                    .thenReturn(CompletableFuture.completedFuture(null));

            assertThatThrownBy(() -> orderService.createOrder(sampleRequest()))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "CUSTOMER_PROFILE_PENDING");
        }

        @Test
        @DisplayName("Pricing wait timeout — cancel waiter and still return order from DB")
        void given_pricingTimeout_when_createOrder_then_cancelsPricingAndReturnsFetchedOrder() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(true);
            when(orderTransactionalHelper.saveOrderAndOutbox(eq(customerId), any())).thenReturn(orderId);
            @SuppressWarnings("unchecked")
            CompletableFuture<Void> pricingFut = mock(CompletableFuture.class);
            when(pricingFut.get(15, TimeUnit.SECONDS)).thenThrow(new TimeoutException());
            when(pricingSyncCoordinator.waitForPricing(orderId)).thenReturn(pricingFut);

            OrdersRecord stillNew = mockOrderRecord(orderId, customerId, "NEW", 0, null);
            stubFetchOrderByIdAndCustomer(stillNew);

            OrderResponse resp = orderService.createOrder(sampleRequest());

            assertThat(resp.getStatus()).isEqualTo("NEW");
            verify(pricingSyncCoordinator).cancelWaiter(orderId);
        }

        @Test
        @DisplayName("Pricing wait generic exception — cancel waiter and return order")
        void given_pricingWaitInterrupted_when_createOrder_then_cancelsAndReturnsOrder() throws Exception {
            when(customerService.customerExists(customerId)).thenReturn(true);
            when(orderTransactionalHelper.saveOrderAndOutbox(eq(customerId), any())).thenReturn(orderId);
            @SuppressWarnings("unchecked")
            CompletableFuture<Void> pricingFut = mock(CompletableFuture.class);
            when(pricingFut.get(15, TimeUnit.SECONDS)).thenThrow(new RuntimeException("boom"));
            when(pricingSyncCoordinator.waitForPricing(orderId)).thenReturn(pricingFut);
            stubFetchOrderByIdAndCustomer(mockOrderRecord(orderId, customerId, "NEW", 0, null));

            OrderResponse resp = orderService.createOrder(sampleRequest());

            assertThat(resp.getId()).isEqualTo(orderId);
            verify(pricingSyncCoordinator).cancelWaiter(orderId);
        }
    }

    @Nested
    @DisplayName("getOrder")
    class GetOrder {

        @Test
        @DisplayName("Row exists for customer — returns mapped response with null price when no minor units")
        void given_orderOwnedByCustomer_when_getOrder_then_returnsResponse() {
            OrdersRecord rec = mockOrderRecord(orderId, customerId, "NEW", 0, null);
            stubFetchOrderByIdAndCustomer(rec);

            OrderResponse r = orderService.getOrder(orderId);

            assertThat(r).isNotNull();
            assertThat(r.getId()).isEqualTo(orderId);
            assertThat(r.getPrice()).isNull();
        }

        @Test
        @DisplayName("No row — null (wrong id or other customer)")
        void given_noRow_when_getOrder_then_null() {
            stubFetchOrderByIdAndCustomer(null);

            assertThat(orderService.getOrder(orderId)).isNull();
        }

        @Test
        @DisplayName("Security principal not a String UUID — ServiceException INVALID_SECURITY_CONTEXT")
        void given_nonStringPrincipal_when_getOrder_then_invalidContext() {
            setInvalidPrincipal(12345);

            assertThatThrownBy(() -> orderService.getOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_SECURITY_CONTEXT");
        }

        @Test
        @DisplayName("Null authentication on context — UNAUTHENTICATED")
        void given_nullAuthentication_when_getOrder_then_unauthenticated() {
            SecurityContext ctx = mock(SecurityContext.class);
            when(ctx.getAuthentication()).thenReturn(null);
            SecurityContextHolder.setContext(ctx);

            assertThatThrownBy(() -> orderService.getOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "UNAUTHENTICATED");
        }

        @Test
        @DisplayName("Malformed UUID string in principal — INVALID_SECURITY_CONTEXT")
        void given_invalidUuidPrincipal_when_getOrder_then_invalidContext() {
            Authentication auth = mock(Authentication.class);
            when(auth.getPrincipal()).thenReturn("not-a-uuid");
            when(auth.isAuthenticated()).thenReturn(true);
            SecurityContext ctx = mock(SecurityContext.class);
            when(ctx.getAuthentication()).thenReturn(auth);
            SecurityContextHolder.setContext(ctx);

            assertThatThrownBy(() -> orderService.getOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_SECURITY_CONTEXT");
        }

        @Test
        @DisplayName("Admin can load another customer's order (single where on id)")
        void given_admin_when_getOrderForOtherCustomer_then_returnsOrder() {
            bindAdminContext();
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            OrdersRecord rec = mockOrderRecord(orderId, other, "NEW", 0, null);
            stubSelectOrderById(rec);

            OrderResponse r = orderService.getOrder(orderId);

            assertThat(r).isNotNull();
            assertThat(r.getCustomerId()).isEqualTo(other);
        }
    }

    @Nested
    @DisplayName("listMyOrders / listOrdersForAdmin")
    class ListOrders {

        @Test
        @DisplayName("Invalid sort format — ORD_VALIDATION")
        void given_badSortFormat_when_listMyOrders_then_validationError() {
            assertThatThrownBy(() -> orderService.listMyOrders(0, 10, "nodesc", null))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORD_VALIDATION");
        }

        @Test
        @DisplayName("Invalid sort direction — ORD_VALIDATION")
        void given_badSortDirection_when_listMyOrders_then_validationError() {
            assertThatThrownBy(() -> orderService.listMyOrders(0, 10, "createdAt,up", null))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORD_VALIDATION");
        }

        @Test
        @DisplayName("Unsupported field — ORD_VALIDATION")
        void given_unsupportedSortField_when_listOrdersForAdmin_then_validationError() {
            bindAdminContext();
            assertThatThrownBy(() -> orderService.listOrdersForAdmin(0, 10, "foo,asc", null, null))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORD_VALIDATION");
        }

        @Test
        @DisplayName("Happy path — listMyOrders maps rows for current customer")
        void given_validSort_when_listMyOrders_then_returnsMappedList() {
            OrdersRecord r = mockOrderRecord(orderId, customerId, "NEW", 0, 100L);
            stubListOrdersFetch(List.of(r));

            List<OrderResponse> list = orderService.listMyOrders(0, 10, "createdAt,desc", null);

            assertThat(list).hasSize(1);
            assertThat(list.get(0).getId()).isEqualTo(orderId);
            assertThat(list.get(0).getPrice()).isEqualByComparingTo(BigDecimal.ONE);
        }

        @Test
        @DisplayName("Trimmed sort tokens accepted")
        void given_trimmedSort_when_listMyOrders_then_ok() {
            stubListOrdersFetch(List.of());

            orderService.listMyOrders(0, 5, "  id , ASC ", null);

            verify(dsl).selectFrom(ORDERS);
        }

        @Test
        @DisplayName("Admin: oversized size param clamped to 100 on limit()")
        void given_adminAndHugeSize_when_listOrdersForAdmin_then_limitClampedTo100() {
            bindAdminContext();
            SelectSeekStep1 seek = stubListOrdersFetch(List.of());
            orderService.listOrdersForAdmin(0, 999, "createdAt,desc", null, null);
            verify(seek).limit(100);
        }

        @Test
        @DisplayName("Customer: status filter on listMyOrders")
        void given_customerAndStatusFilter_when_listMyOrders_then_ok() {
            stubListOrdersFetch(List.of());
            orderService.listMyOrders(0, 10, "createdAt,desc", "NEW");
            verify(dsl).selectFrom(ORDERS);
        }

        @Test
        @DisplayName("Customer: listOrdersForAdmin — ORDER_ADMIN_ONLY / FORBIDDEN")
        void given_customer_when_listOrdersForAdmin_then_forbidden() {
            assertThatThrownBy(() -> orderService.listOrdersForAdmin(0, 10, "createdAt,desc", null, null))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_ADMIN_ONLY")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("Admin: may pass arbitrary userId filter")
        void given_adminAndForeignUserId_when_listOrdersForAdmin_then_ok() {
            bindAdminContext();
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            stubListOrdersFetch(List.of());
            orderService.listOrdersForAdmin(0, 10, "createdAt,desc", null, other);
            verify(dsl).selectFrom(ORDERS);
        }
    }

    @Nested
    @DisplayName("confirmOrder")
    class ConfirmOrder {

        @Test
        @DisplayName("Order not found — ORDER_NOT_FOUND")
        void given_missingOrder_when_confirmOrder_then_notFound() {
            stubSelectOrderById(null);

            assertThatThrownBy(() -> orderService.confirmOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_NOT_FOUND")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("Status not PRICED — ORDER_INVALID_STATE")
        void given_orderNew_when_confirmOrder_then_conflict() {
            OrdersRecord order = mockOrderRecord(orderId, customerId, "NEW", 1, null);
            stubSelectOrderById(order);

            assertThatThrownBy(() -> orderService.confirmOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_INVALID_STATE")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);
        }

        @Test
        @DisplayName("Optimistic lock — 0 rows updated — ORDER_CONCURRENT_UPDATE")
        void given_staleVersion_when_confirmOrder_then_concurrentUpdate() {
            OrdersRecord order = mockOrderRecord(orderId, customerId, "PRICED", 2, null);
            stubSelectOrderById(order);
            stubOrdersUpdateExecute(0);

            assertThatThrownBy(() -> orderService.confirmOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_CONCURRENT_UPDATE")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT);
        }

        @Test
        @DisplayName("Success: update + outbox JSON + store")
        void given_pricedOrder_when_confirmOrder_then_updatesStatusAndStoresOutbox() throws Exception {
            // Mockito mock does not apply in-memory field mutation from order.setStatus("CONFIRMED").
            String[] status = {"PRICED"};
            OrdersRecord order = mock(OrdersRecord.class);
            when(order.getId()).thenReturn(orderId);
            when(order.getCustomerId()).thenReturn(customerId);
            when(order.getPickupAddress()).thenReturn("pick");
            when(order.getPickupPincode()).thenReturn("1234567");
            when(order.getDropoffAddress()).thenReturn("drop");
            when(order.getDropoffPincode()).thenReturn("7654321");
            when(order.getWeightKg()).thenReturn(BigDecimal.ONE);
            when(order.getStatus()).thenAnswer(invocation -> status[0]);
            when(order.getVersion()).thenReturn(3);
            when(order.getPriceMinor()).thenReturn(null);
            when(order.getCurrency()).thenReturn("USD");
            when(order.getCreatedAt()).thenReturn(OffsetDateTime.now());
            Mockito.doAnswer(inv -> {
                status[0] = "CONFIRMED";
                return order;
            }).when(order).setStatus("CONFIRMED");

            stubSelectOrderById(order);
            stubOrdersUpdateExecute(1);
            stubOrdersOutboxJdbcInsertExecute();

            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            OrderResponse resp = orderService.confirmOrder(orderId);

            assertThat(resp.getStatus()).isEqualTo("CONFIRMED");
            verify(dsl, times(1)).query(any(String.class), any(Object[].class));
            verify(objectMapper).writeValueAsString(any());
        }

        @Test
        @DisplayName("Non-admin cannot confirm another customer's order — ORDER_NOT_FOUND")
        void given_wrongCustomer_when_confirmOrder_then_notFound() {
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            OrdersRecord order = mockOrderRecord(orderId, other, "PRICED", 1, null);
            stubSelectOrderById(order);

            assertThatThrownBy(() -> orderService.confirmOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_NOT_FOUND")
                    .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
        }

        @Test
        @DisplayName("Outbox serialization failure — runtime propagates (transactional boundary is service layer)")
        void given_objectMapperFails_when_confirmOrder_then_runtime() throws Exception {
            OrdersRecord order = mockOrderRecord(orderId, customerId, "PRICED", 1, null);
            stubSelectOrderById(order);
            stubOrdersUpdateExecute(1);
            when(objectMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("json") {});

            assertThatThrownBy(() -> orderService.confirmOrder(orderId))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Failed to serialize order.confirmed");
            verify(dsl, never()).query(any(String.class), any(Object[].class));
        }
    }

    @Nested
    @DisplayName("cancelOrder")
    class CancelOrder {

        @Test
        @DisplayName("Missing order — ORDER_NOT_FOUND")
        void given_missing_when_cancelOrder_then_notFound() {
            stubSelectOrderById(null);
            assertThatThrownBy(() -> orderService.cancelOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_NOT_FOUND");
        }

        @Test
        @DisplayName("Non-admin other customer — ORDER_NOT_FOUND")
        void given_wrongCustomer_when_cancelOrder_then_notFound() {
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            stubSelectOrderById(mockOrderRecord(orderId, other, "NEW", 1, null));
            assertThatThrownBy(() -> orderService.cancelOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_NOT_FOUND");
        }

        @Test
        @DisplayName("SHIPPED — ORDER_NOT_CANCELLABLE")
        void given_shipped_when_cancelOrder_then_conflict() {
            stubSelectOrderById(mockOrderRecord(orderId, customerId, "SHIPPED", 1, null));
            assertThatThrownBy(() -> orderService.cancelOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "ORDER_NOT_CANCELLABLE");
        }

        @Test
        @DisplayName("Success — CANCELLED + optimistic lock")
        void given_newOwnOrder_when_cancelOrder_then_cancelled() {
            String[] status = {"NEW"};
            OrdersRecord order = mock(OrdersRecord.class);
            when(order.getId()).thenReturn(orderId);
            when(order.getCustomerId()).thenReturn(customerId);
            when(order.getPickupAddress()).thenReturn("pick");
            when(order.getDropoffAddress()).thenReturn("drop");
            when(order.getWeightKg()).thenReturn(BigDecimal.ONE);
            when(order.getStatus()).thenAnswer(invocation -> status[0]);
            when(order.getVersion()).thenReturn(2);
            when(order.getPriceMinor()).thenReturn(null);
            when(order.getCurrency()).thenReturn("USD");
            when(order.getCreatedAt()).thenReturn(OffsetDateTime.now());
            Mockito.doAnswer(inv -> {
                status[0] = "CANCELLED";
                return order;
            }).when(order).setStatus("CANCELLED");

            stubSelectOrderById(order);
            stubOrdersUpdateExecute(1);

            OrderResponse resp = orderService.cancelOrder(orderId);
            assertThat(resp.getStatus()).isEqualTo("CANCELLED");
        }
    }
}
