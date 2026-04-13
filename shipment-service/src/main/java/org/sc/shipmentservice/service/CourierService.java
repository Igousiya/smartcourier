package org.sc.shipmentservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.sc.shipmentservice.dto.ShipmentDtos;
import org.sc.shipmentservice.error.ShipmentProblems;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourierService {

    private final DSLContext dsl;
    private final SecurityContextHelper security;

    public ShipmentDtos.PageResponse<ShipmentDtos.CourierResponse> listCouriers(int page, int size) {
        if (!security.isAdmin()) {
            log.warn("Courier list denied: caller is not ADMIN");
            throw ShipmentProblems.courierAdminOnly();
        }
        log.debug("Admin listing couriers page={} size={}", page, size);
        int safeSize = Math.min(100, Math.max(1, size));
        int p = Math.max(0, page);

        long total = dsl.fetchOne("select count(*) as c from courier").get("c", Long.class);
        List<Record> rows = dsl.fetch(
                "select * from courier order by created_at desc limit ? offset ?",
                safeSize,
                p * safeSize);

        List<ShipmentDtos.CourierResponse> content = rows.stream().map(this::mapCourier).toList();
        int totalPages = safeSize == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return ShipmentDtos.PageResponse.<ShipmentDtos.CourierResponse>builder()
                .content(content)
                .page(p)
                .size(safeSize)
                .totalElements(total)
                .totalPages(totalPages)
                .build();
    }

    public ShipmentDtos.CourierResponse getMyCourierProfile() {
        if (!security.hasCourierRole()) {
            log.warn("My courier profile denied: token lacks COURIER role");
            throw ShipmentProblems.courierRoleRequired();
        }
        UUID userId = security.currentUserId();
        Record c = dsl.fetchOne("select * from courier where user_id = ?", userId);
        if (c == null) {
            log.warn("My courier profile: no courier row for userId={}", userId);
            throw ShipmentProblems.notRegisteredCourier(userId);
        }
        log.debug("My courier profile userId={} courierId={}", userId, c.get("id", UUID.class));
        return mapCourier(c);
    }

    private ShipmentDtos.CourierResponse mapCourier(Record r) {
        return ShipmentDtos.CourierResponse.builder()
                .id(r.get("id", UUID.class))
                .userId(r.get("user_id", UUID.class))
                .name(r.get("name", String.class))
                .phone(r.get("phone", String.class))
                .createdAt(r.get("created_at", OffsetDateTime.class))
                .build();
    }
}
