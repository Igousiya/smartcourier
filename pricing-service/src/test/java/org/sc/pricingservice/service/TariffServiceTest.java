package org.sc.pricingservice.service;

import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.SelectConditionStep;
import org.jooq.SelectJoinStep;
import org.jooq.SelectSeekStep1;
import org.jooq.SortField;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.sc.common.error.ServiceException;
import org.sc.pricingservice.dto.CreateTariffRequest;
import org.sc.pricingservice.dto.TariffResponse;
import org.sc.pricingservice.jooq.tables.pojos.Tariffs;
import org.sc.pricingservice.jooq.tables.records.TariffsRecord;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.sc.pricingservice.jooq.Tables.TARIFFS;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressWarnings({"unchecked", "rawtypes"})
class TariffServiceTest {

    @Mock
    private DSLContext dsl;

    @InjectMocks
    private TariffService tariffService;

    @Test
    @DisplayName("getTariffById missing — TARIFF_NOT_FOUND")
    void given_unknownId_when_getTariffById_then_notFound() {
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(TARIFFS);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        when(cond.fetchOneInto(Tariffs.class)).thenReturn(null);

        assertThatThrownBy(() -> tariffService.getTariffById(999))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", "TARIFF_NOT_FOUND")
                .hasFieldOrPropertyWithValue("status", HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("getTariffById found — mapped response")
    void given_row_when_getTariffById_then_ok() {
        Tariffs t = new Tariffs(1, 100L, 200L, 300L, "USD", OffsetDateTime.now());
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(TARIFFS);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        when(cond.fetchOneInto(Tariffs.class)).thenReturn(t);

        TariffResponse r = tariffService.getTariffById(1);
        assertThat(r.id()).isEqualTo(1);
        assertThat(r.currency()).isEqualTo("USD");
        assertThat(r.baseFeeMinor()).isEqualTo(100L);
    }

    @Test
    @DisplayName("listAllTariffs returns ordered dtos")
    void when_listAllTariffs_then_mapsRows() {
        Tariffs t = new Tariffs(2, 10L, 20L, 30L, "INR", OffsetDateTime.now());
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectSeekStep1 seek = mock(SelectSeekStep1.class);
        Mockito.doReturn(from).when(dsl).selectFrom(TARIFFS);
        Mockito.doReturn(seek).when(from).orderBy(any(SortField.class));
        when(seek.fetchInto(Tariffs.class)).thenReturn(List.of(t));

        List<TariffResponse> list = tariffService.listAllTariffs();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).id()).isEqualTo(2);
    }

    @Test
    @DisplayName("createTariff inserts and reloads row")
    void when_createTariff_then_returnsDto() {
        CreateTariffRequest req = new CreateTariffRequest();
        req.setBaseFeeMinor(1L);
        req.setPerKmFeeMinor(2L);
        req.setPerKgFeeMinor(3L);
        req.setCurrency("EUR");
        req.setEffectiveFrom(OffsetDateTime.parse("2026-06-01T00:00:00Z"));

        TariffsRecord newRec = mock(TariffsRecord.class);
        when(newRec.getId()).thenReturn(42);
        when(dsl.newRecord(TARIFFS)).thenReturn(newRec);

        Tariffs loaded = new Tariffs(42, 1L, 2L, 3L, "EUR", req.getEffectiveFrom());
        SelectJoinStep from = mock(SelectJoinStep.class);
        SelectConditionStep cond = mock(SelectConditionStep.class);
        Mockito.doReturn(from).when(dsl).selectFrom(TARIFFS);
        Mockito.doReturn(cond).when(from).where(any(Condition.class));
        when(cond.fetchOneInto(Tariffs.class)).thenReturn(loaded);

        TariffResponse r = tariffService.createTariff(req);
        assertThat(r.id()).isEqualTo(42);
        assertThat(r.currency()).isEqualTo("EUR");
        Mockito.verify(newRec).store();
    }
}
