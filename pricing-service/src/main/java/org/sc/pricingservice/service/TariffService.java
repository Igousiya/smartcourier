package org.sc.pricingservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.sc.pricingservice.dto.CreateTariffRequest;
import org.sc.pricingservice.dto.TariffResponse;
import org.sc.pricingservice.error.PricingProblems;
import org.sc.pricingservice.jooq.tables.pojos.Tariffs;
import org.sc.pricingservice.jooq.tables.records.TariffsRecord;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

import static org.sc.pricingservice.jooq.Tables.TARIFFS;

@Service
@RequiredArgsConstructor
@Slf4j
public class TariffService {

    private final DSLContext dsl;

    public Tariffs getLatestTariff() {
        return dsl.selectFrom(TARIFFS)
                .where(TARIFFS.EFFECTIVE_FROM.le(OffsetDateTime.now()))
                .orderBy(TARIFFS.EFFECTIVE_FROM.desc())
                .limit(1)
                .fetchOneInto(Tariffs.class);
    }

    public List<TariffResponse> listAllTariffs() {
        return dsl.selectFrom(TARIFFS)
                .orderBy(TARIFFS.EFFECTIVE_FROM.desc())
                .fetchInto(Tariffs.class)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public TariffResponse getTariffById(int id) {
        Tariffs row = dsl.selectFrom(TARIFFS)
                .where(TARIFFS.ID.eq(id))
                .fetchOneInto(Tariffs.class);
        if (row == null) {
            log.debug("Tariff not found id={}", id);
            throw PricingProblems.tariffNotFound(id);
        }
        return toResponse(row);
    }

    public TariffResponse createTariff(CreateTariffRequest request) {
        OffsetDateTime effective = request.getEffectiveFrom() != null
                ? request.getEffectiveFrom()
                : OffsetDateTime.now();
        String currency = request.getCurrency() != null && !request.getCurrency().isBlank()
                ? request.getCurrency().trim()
                : "INR";

        TariffsRecord rec = dsl.newRecord(TARIFFS);
        rec.setBaseFeeMinor(request.getBaseFeeMinor());
        rec.setPerKmFeeMinor(request.getPerKmFeeMinor());
        rec.setPerKgFeeMinor(request.getPerKgFeeMinor());
        rec.setCurrency(currency);
        rec.setEffectiveFrom(effective);
        rec.store();

        Tariffs loaded = dsl.selectFrom(TARIFFS)
                .where(TARIFFS.ID.eq(rec.getId()))
                .fetchOneInto(Tariffs.class);
        return toResponse(loaded);
    }

    private TariffResponse toResponse(Tariffs t) {
        return new TariffResponse(
                t.getId(),
                t.getBaseFeeMinor(),
                t.getPerKmFeeMinor(),
                t.getPerKgFeeMinor(),
                t.getCurrency(),
                t.getEffectiveFrom());
    }
}
