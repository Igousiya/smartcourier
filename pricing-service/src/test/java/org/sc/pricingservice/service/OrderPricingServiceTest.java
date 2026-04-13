package org.sc.pricingservice.service;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.SelectConditionStep;
import org.jooq.SelectJoinStep;
import org.jooq.SelectLimitPercentStep;
import org.jooq.SelectSeekStep1;
import org.jooq.SortField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.sc.common.error.ServiceException;
import org.sc.pricingservice.dto.OrderPricingResponse;
import org.sc.pricingservice.jooq.tables.records.PriceHistoryRecord;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.sc.pricingservice.jooq.Tables.PRICE_HISTORY;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressWarnings({"unchecked", "rawtypes"})
class OrderPricingServiceTest {

    @Mock
    private DSLContext dsl;

    @InjectMocks
    private OrderPricingService orderPricingService;

    private final UUID customerId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID orderId = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @BeforeEach
    void customerAuth() {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                customerId.toString(), null, List.of());
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void adminAuth() {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                customerId.toString(), null, List.of(new SimpleGrantedAuthority("ADMIN")));
        SecurityContext ctx = mock(SecurityContext.class);
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
    }

    private void stubFetchLatestPrice(PriceHistoryRecord rowOrNull) {
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        SelectSeekStep1 seek = mock(SelectSeekStep1.class);
        SelectLimitPercentStep lim = mock(SelectLimitPercentStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(PRICE_HISTORY);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        Mockito.doReturn(seek).when(cond).orderBy(any(SortField.class));
        Mockito.doReturn(lim).when(seek).limit(anyInt());
        when(lim.fetchOne()).thenReturn(rowOrNull);
    }

    private PriceHistoryRecord priceRow(UUID ownerId, long minor) {
        PriceHistoryRecord r = mock(PriceHistoryRecord.class);
        when(r.getOrderId()).thenReturn(orderId);
        when(r.getCustomerId()).thenReturn(ownerId);
        when(r.getPriceMinor()).thenReturn(minor);
        when(r.getCurrency()).thenReturn("INR");
        when(r.getCalculatedAt()).thenReturn(OffsetDateTime.parse("2026-01-01T12:00:00Z"));
        return r;
    }

    @Nested
    @DisplayName("getPricingForOrder")
    class GetPricing {

        @Test
        @DisplayName("No row — PRICING_NOT_FOUND")
        void given_noHistory_when_get_then_notFound() {
            stubFetchLatestPrice(null);
            assertThatThrownBy(() -> orderPricingService.getPricingForOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "PRICING_NOT_FOUND");
        }

        @Test
        @DisplayName("Customer: own order — returns price")
        void given_ownOrder_when_get_then_ok() {
            stubFetchLatestPrice(priceRow(customerId, 9999L));
            OrderPricingResponse r = orderPricingService.getPricingForOrder(orderId);
            assertThat(r.getOrderId()).isEqualTo(orderId);
            assertThat(r.getCustomerId()).isEqualTo(customerId);
            assertThat(r.getPrice().toPlainString()).isEqualTo("99.99");
            assertThat(r.getCurrency()).isEqualTo("INR");
        }

        @Test
        @DisplayName("Customer: other owner's row — PRICING_NOT_FOUND")
        void given_otherCustomer_when_get_then_notFound() {
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            stubFetchLatestPrice(priceRow(other, 100L));
            assertThatThrownBy(() -> orderPricingService.getPricingForOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "PRICING_NOT_FOUND");
        }

        @Test
        @DisplayName("Customer: legacy row without customer_id — PRICING_NOT_FOUND")
        void given_nullCustomerOnRow_when_get_then_notFound() {
            PriceHistoryRecord r = priceRow(null, 100L);
            when(r.getCustomerId()).thenReturn(null);
            stubFetchLatestPrice(r);
            assertThatThrownBy(() -> orderPricingService.getPricingForOrder(orderId))
                    .isInstanceOf(ServiceException.class)
                    .hasFieldOrPropertyWithValue("code", "PRICING_NOT_FOUND");
        }

        @Test
        @DisplayName("Admin: may read any customer's pricing")
        void given_admin_when_getOtherCustomer_then_ok() {
            adminAuth();
            UUID other = UUID.fromString("33333333-3333-3333-3333-333333333333");
            stubFetchLatestPrice(priceRow(other, 500L));
            OrderPricingResponse r = orderPricingService.getPricingForOrder(orderId);
            assertThat(r.getCustomerId()).isEqualTo(other);
            assertThat(r.getPrice()).isEqualByComparingTo("5.00");
        }
    }
}
