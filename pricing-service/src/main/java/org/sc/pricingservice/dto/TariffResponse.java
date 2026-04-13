package org.sc.pricingservice.dto;

import java.time.OffsetDateTime;

public record TariffResponse(
        Integer id,
        Long baseFeeMinor,
        Long perKmFeeMinor,
        Long perKgFeeMinor,
        String currency,
        OffsetDateTime effectiveFrom) {}
