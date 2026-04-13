package org.sc.shipmentservice.service;

import org.jooq.DSLContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourierServiceTest {

    @Mock
    private DSLContext dsl;

    @Mock
    private SecurityContextHelper security;

    @InjectMocks
    private CourierService service;

    @Test
    void listCouriers_nonAdmin_forbidden() {
        when(security.isAdmin()).thenReturn(false);

        assertThatThrownBy(() -> service.listCouriers(0, 10))
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> {
                    ServiceException se = (ServiceException) ex;
                    assertThat(se.getCode()).isEqualTo("COURIER_ADMIN_ONLY");
                    assertThat(se.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                });
    }

    @Test
    void getMyCourierProfile_withoutCourierRole_forbidden() {
        when(security.hasCourierRole()).thenReturn(false);

        assertThatThrownBy(() -> service.getMyCourierProfile())
                .isInstanceOf(ServiceException.class)
                .satisfies(ex -> assertThat(((ServiceException) ex).getCode()).isEqualTo("COURIER_ROLE_REQUIRED"));
    }

}
