package org.sc.pricingservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.pricingservice.dto.OrderPricingResponse;
import org.sc.pricingservice.error.PricingProblems;
import org.sc.pricingservice.jooq.tables.records.PriceHistoryRecord;
import org.sc.pricingservice.support.SecurityUserId;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

import static org.sc.pricingservice.jooq.Tables.PRICE_HISTORY;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderPricingService {

    private static final String ADMIN_AUTHORITY = "ADMIN";

    private final DSLContext dsl;

    /**
     * Latest calculated price for an order. Admins may read any order; users only when
     * {@code price_history.customer_id} matches their JWT subject.
     */
    public OrderPricingResponse getPricingForOrder(UUID orderId) {
        PriceHistoryRecord row = dsl.selectFrom(PRICE_HISTORY)
                .where(PRICE_HISTORY.ORDER_ID.eq(orderId))
                .orderBy(PRICE_HISTORY.CALCULATED_AT.desc())
                .limit(1)
                .fetchOne();

        if (row == null) {
            log.debug("No price_history row for orderId={}", orderId);
            throw PricingProblems.pricingNotFound(orderId);
        }

        if (!isAdmin()) {
            UUID customerId = SecurityUserId.requireCurrentUserUuid();
            if (row.getCustomerId() == null || !row.getCustomerId().equals(customerId)) {
                log.warn(
                        "Pricing access denied: orderId={} actingCustomerId={} rowCustomerId={}",
                        orderId,
                        customerId,
                        row.getCustomerId());
                throw PricingProblems.pricingNotVisibleToCustomer(orderId);
            }
        }

        log.debug("Returning pricing for orderId={}", orderId);
        return new OrderPricingResponse(
                row.getOrderId(),
                row.getCustomerId(),
                BigDecimal.valueOf(row.getPriceMinor()).divide(BigDecimal.valueOf(100)),
                row.getCurrency(),
                row.getCalculatedAt());
    }

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> ADMIN_AUTHORITY.equals(a) || ("ROLE_" + ADMIN_AUTHORITY).equals(a));
    }
}
