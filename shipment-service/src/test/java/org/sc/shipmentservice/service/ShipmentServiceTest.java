package org.sc.shipmentservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock
    private DSLContext dsl;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private SecurityContextHelper security;

    @InjectMocks
    private ShipmentService service;

    @Test
    void searchShipmentsAdmin_nonAdmin_forbidden() {
        when(security.isAdmin()).thenReturn(false);

        assertThatThrownBy(() -> service.searchShipmentsAdmin(0, 10, null, null, null, null, null, null, null, null))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo("SHIPMENT_ADMIN_ONLY");
                    assertThat(se.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
    }

    @Test
    void searchShipmentsAdmin_invalidStatus_returnsValidationErrorWithDetails() {
        when(security.isAdmin()).thenReturn(true);

        assertThatThrownBy(
                        () -> service.searchShipmentsAdmin(0, 10, "NOT_A_REAL_STATUS", null, null, null, null, null, null, null))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo("SHIPMENT_VALIDATION");
                    assertThat(se.getDetails()).anyMatch(d -> d.startsWith("provided="));
                    assertThat(se.getDetails()).anyMatch(d -> d.startsWith("allowed="));
                });
    }

    @Test
    void getAssignedShipments_courierCannotUseAnotherCourierFilter() {
        UUID mine = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        when(security.isAdmin()).thenReturn(false);
        when(security.hasCourierRole()).thenReturn(true);
        when(security.requireCourierEntityId()).thenReturn(mine);

        assertThatThrownBy(() -> service.getAssignedShipments(other))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo("SHIPMENT_ACCESS_DENIED");
                    assertThat(se.getMessage()).contains("only view assignments for your own");
                });
    }

    @Test
    void getAssignedShipments_neitherAdminNorCourier_forbidden() {
        when(security.isAdmin()).thenReturn(false);
        when(security.hasCourierRole()).thenReturn(false);

        assertThatThrownBy(() -> service.getAssignedShipments(null))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> assertThat(((ServiceException) ex).getCode()).isEqualTo("SHIPMENT_ACCESS_DENIED"));
    }

    @Test
    void getShipmentById_whenRowMissing_notFound() {
        UUID id = UUID.randomUUID();
        when(dsl.fetchOne(eq("select * from shipment where id = ?"), eq(id))).thenReturn(null);

        assertThatThrownBy(() -> service.getShipmentById(id))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> assertThat(((ServiceException) ex).getCode()).isEqualTo("SHIPMENT_NOT_FOUND"));
    }

    @Test
    void getShipmentById_courierViewsUnassignedShipment_notVisible() {
        UUID shipmentId = UUID.randomUUID();
        UUID myCourier = UUID.randomUUID();
        UUID assignedCourier = UUID.randomUUID();
        Record row = org.mockito.Mockito.mock(Record.class);
        when(row.get("courier_id", UUID.class)).thenReturn(assignedCourier);
        when(dsl.fetchOne(eq("select * from shipment where id = ?"), eq(shipmentId))).thenReturn(row);
        when(security.isAdmin()).thenReturn(false);
        when(security.hasCourierRole()).thenReturn(true);
        when(security.tryCourierEntityId()).thenReturn(java.util.Optional.of(myCourier));

        assertThatThrownBy(() -> service.getShipmentById(shipmentId))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo("SHIPMENT_NOT_FOUND");
                    assertThat(se.getMessage()).contains("permission");
                });
    }

    @Test
    void verifyCourierOwnership_viaAccept_wrongAssignee_forbidden() {
        UUID shipmentId = UUID.randomUUID();
        UUID actingCourier = UUID.randomUUID();
        UUID assignedCourier = UUID.randomUUID();
        Record row = org.mockito.Mockito.mock(Record.class);
        when(row.get("courier_id", UUID.class)).thenReturn(assignedCourier);
        when(security.requireCourierEntityId()).thenReturn(actingCourier);
        when(dsl.fetchOne(eq("select * from shipment where id = ?"), eq(shipmentId))).thenReturn(row);

        assertThatThrownBy(() -> service.acceptShipment(shipmentId))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> assertThat(((ServiceException) ex).getCode()).isEqualTo("SHIPMENT_ACCESS_DENIED"));
    }
}
