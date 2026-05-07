package org.sc.shipmentservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.sc.shipmentservice.dto.Events;
import org.sc.shipmentservice.dto.ShipmentDtos;
import org.sc.shipmentservice.dto.ShipmentStatus;
import org.sc.shipmentservice.error.ShipmentProblems;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShipmentService {

    private static final String ACTIVE_ASSIGNED_STATUSES =
            "('ASSIGNED', 'ACCEPTED', 'PICKED_UP', 'IN_TRANSIT')";

    private final DSLContext dsl;
    private final ObjectMapper objectMapper;
    private final SecurityContextHelper security;

    public ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse> searchShipmentsAdmin(
            int page,
            int size,
            String status,
            UUID courierId,
            UUID orderId,
            UUID shipmentId,
            OffsetDateTime createdAfter,
            OffsetDateTime createdBefore,
            OffsetDateTime assignedAfter,
            OffsetDateTime assignedBefore) {
        if (!security.isAdmin()) {
            log.warn("Denied admin shipment search: principal is not ADMIN");
            throw ShipmentProblems.shipmentAdminOnly();
        }
        log.debug(
                "Admin shipment search page={} size={} status={} courierId={} orderId={} shipmentId={} created=[{},{}] assigned=[{},{}]",
                page,
                size,
                status,
                courierId,
                orderId,
                shipmentId,
                createdAfter,
                createdBefore,
                assignedAfter,
                assignedBefore);
        StringBuilder w = new StringBuilder("1=1");
        List<Object> binds = new ArrayList<>();
        appendStatusFilter(w, binds, status);
        if (courierId != null) {
            w.append(" and courier_id = ?");
            binds.add(courierId);
        }
        if (orderId != null) {
            w.append(" and order_id = ?");
            binds.add(orderId);
        }
        if (shipmentId != null) {
            w.append(" and id = ?");
            binds.add(shipmentId);
        }
        if (createdAfter != null) {
            w.append(" and created_at >= ?");
            binds.add(Timestamp.from(createdAfter.toInstant()));
        }
        if (createdBefore != null) {
            w.append(" and created_at <= ?");
            binds.add(Timestamp.from(createdBefore.toInstant()));
        }
        if (assignedAfter != null) {
            w.append(" and assigned_at is not null and assigned_at >= ?");
            binds.add(Timestamp.from(assignedAfter.toInstant()));
        }
        if (assignedBefore != null) {
            w.append(" and assigned_at is not null and assigned_at <= ?");
            binds.add(Timestamp.from(assignedBefore.toInstant()));
        }
        return fetchShipmentPage(w.toString(), binds, page, size);
    }

    /**
     * Paginated shipments for a courier (any status). Used by courier history ({@link #listMyShipmentHistory}).
     */
    public ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse> pageShipmentsForCourier(
            UUID courierId, int page, int size, String status, String sort) {
        StringBuilder w = new StringBuilder("courier_id = ?");
        List<Object> binds = new ArrayList<>();
        binds.add(courierId);
        appendStatusFilter(w, binds, status);
        return fetchShipmentPage(w.toString(), binds, page, size, sort);
    }

    /**
     * Logged-in courier: full work history with optional status filter and sort direction.
     */
    public ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse> listMyShipmentHistory(
            int page, int size, String status, String sort) {
        UUID courierEntityId = security.requireCourierEntityId();
        log.debug("Courier my-history courierEntityId={} page={} size={} status={} sort={}",
                courierEntityId, page, size, status, sort);
        return pageShipmentsForCourier(courierEntityId, page, size, status, sort);
    }

    /**
     * Admin: all active-route shipments; optional {@code courierId}. Courier: only own assignments.
     */
    public List<ShipmentDtos.ShipmentResponse> getAssignedShipments(UUID courierIdQuery) {
        if (security.isAdmin()) {
            log.debug("Assigned shipments (admin) courierIdFilter={}", courierIdQuery);
            if (courierIdQuery != null) {
                return dsl.fetch(
                                "select * from shipment where courier_id = ? and status in "
                                        + ACTIVE_ASSIGNED_STATUSES
                                        + " order by assigned_at desc nulls last, created_at desc",
                                courierIdQuery)
                        .stream()
                        .map(this::mapToResponse)
                        .toList();
            }
            return dsl.fetch(
                            "select * from shipment where status in "
                                    + ACTIVE_ASSIGNED_STATUSES
                                    + " order by assigned_at desc nulls last, created_at desc")
                    .stream()
                    .map(this::mapToResponse)
                    .toList();
        }
        if (security.hasCourierRole()) {
            UUID mine = security.requireCourierEntityId();
            if (courierIdQuery != null && !courierIdQuery.equals(mine)) {
                log.warn(
                        "Courier {} attempted to list assignments filtered by another courier {}",
                        mine,
                        courierIdQuery);
                throw ShipmentProblems.cannotViewOtherCourierAssignments(courierIdQuery);
            }
            log.debug("Assigned shipments (courier) courierEntityId={}", mine);
            return listActiveAssignmentsForCourier(mine);
        }
        log.warn("Assigned shipments denied: caller is neither ADMIN nor COURIER");
        throw ShipmentProblems.shipmentForbiddenCaller();
    }

    public ShipmentDtos.ShipmentResponse getShipmentById(UUID shipmentId) {
        Record row = findShipmentOrThrow(shipmentId);
        if (security.isAdmin()) {
            log.debug("Shipment detail (admin) shipmentId={}", shipmentId);
            return mapToResponse(row);
        }
        if (security.hasCourierRole()) {
            UUID courierEntityId = security.tryCourierEntityId().orElse(null);
            UUID assigned = row.get("courier_id", UUID.class);
            if (courierEntityId != null && courierEntityId.equals(assigned)) {
                log.debug("Shipment detail (courier) shipmentId={} courierEntityId={}", shipmentId, courierEntityId);
                return mapToResponse(row);
            }
            log.warn(
                    "Shipment detail denied: shipmentId={} actingCourierId={} assignedCourierId={}",
                    shipmentId,
                    courierEntityId,
                    assigned);
        } else {
            log.warn("Shipment detail denied: shipmentId={} caller has no ADMIN/COURIER view rights", shipmentId);
        }
        throw ShipmentProblems.shipmentNotVisible(shipmentId);
    }

    private List<ShipmentDtos.ShipmentResponse> listActiveAssignmentsForCourier(UUID courierEntityId) {
        return dsl.fetch(
                        "select * from shipment where courier_id = ? and status in "
                                + ACTIVE_ASSIGNED_STATUSES
                                + " order by assigned_at desc nulls last, created_at desc",
                        courierEntityId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    /** Translates frontend sort string (e.g. "createdAt,desc") to a safe SQL ORDER BY clause. */
    private String resolveSortClause(String sort) {
        if (sort == null) return "created_at DESC";
        return switch (sort.trim().toLowerCase()) {
            case "createdat,asc",  "created_at,asc"  -> "created_at ASC";
            case "createdat,desc", "created_at,desc" -> "created_at DESC";
            default -> "created_at DESC";
        };
    }

    private ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse> fetchShipmentPage(
            String whereClause, List<Object> baseBinds, int page, int size) {
        return fetchShipmentPage(whereClause, baseBinds, page, size, null);
    }

    private ShipmentDtos.PageResponse<ShipmentDtos.ShipmentResponse> fetchShipmentPage(
            String whereClause, List<Object> baseBinds, int page, int size, String sort) {
        int safeSize = Math.min(100, Math.max(1, size));
        int p = Math.max(0, page);
        String orderBy = resolveSortClause(sort);

        List<Object> countBinds = new ArrayList<>(baseBinds);
        Record countRow = dsl.fetchOne("select count(*) as cnt from shipment where " + whereClause, countBinds.toArray());
        long total = countRow.get("cnt", Long.class);

        List<Object> listBinds = new ArrayList<>(baseBinds);
        listBinds.add(safeSize);
        listBinds.add(p * safeSize);

        List<ShipmentDtos.ShipmentResponse> content = dsl.fetch(
                        "select * from shipment where "
                                + whereClause
                                + " order by " + orderBy + " limit ? offset ?",
                        listBinds.toArray())
                .stream()
                .map(this::mapToResponse)
                .toList();

        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
        return ShipmentDtos.PageResponse.<ShipmentDtos.ShipmentResponse>builder()
                .content(content)
                .page(p)
                .size(safeSize)
                .totalElements(total)
                .totalPages(totalPages)
                .build();
    }

    private void appendStatusFilter(StringBuilder w, List<Object> binds, String status) {
        if (status == null || status.isBlank()) {
            return;
        }
        String normalized = validateStatus(status);
        w.append(" and status = ?");
        binds.add(normalized);
    }

    private String validateStatus(String status) {
        try {
            return ShipmentStatus.valueOf(status.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw ShipmentProblems.invalidStatusFilter(status);
        }
    }

    @Transactional
    public void createShipment(UUID orderId, UUID customerId) {
        UUID shipmentId = UUID.randomUUID();
        dsl.execute(
                "insert into shipment (id, order_id, customer_id, status, created_at) values (?, ?, ?, 'CREATED', now())",
                shipmentId,
                orderId,
                customerId);
        log.info("Shipment created for order: {} customerId={}", orderId, customerId);
        assignCourier(shipmentId);
    }

    @Transactional
    public void assignCourier(UUID shipmentId) {
        Record shipment = findShipmentOrThrow(shipmentId);
        ShipmentStatus currentStatus = ShipmentStatus.valueOf(shipment.get("status", String.class));

        if (!currentStatus.canTransitionTo(ShipmentStatus.ASSIGNED)) {
            log.warn("Cannot assign courier to shipment {} in status {}", shipmentId, currentStatus);
            return;
        }

        Record courier = dsl.fetchOne(
                "select c.* from courier c "
                        + "where c.id not in (select courier_id from shipment_assignment_attempt where shipment_id = ?) "
                        + "order by random() limit 1",
                shipmentId);

        if (courier != null) {
            UUID courierId = courier.get("id", UUID.class);
            transitionTo(shipmentId, ShipmentStatus.ASSIGNED, courierId);
            log.info("Courier {} assigned to shipment {}", courierId, shipmentId);
        } else {
            log.warn("No more couriers available for shipment {}", shipmentId);
            transitionTo(shipmentId, ShipmentStatus.FAILED, null);
        }
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse cancelShipment(UUID shipmentId) {
        UUID courierId = security.requireCourierEntityId();
        Record shipment = findShipmentOrThrow(shipmentId);

        if (!courierId.equals(shipment.get("courier_id", UUID.class))) {
            log.warn(
                    "Cancel denied: shipmentId={} actingCourierId={} assignedCourierId={}",
                    shipmentId,
                    courierId,
                    shipment.get("courier_id", UUID.class));
            throw ShipmentProblems.notAssignedToCourier(shipmentId);
        }

        transitionTo(shipmentId, ShipmentStatus.CANCELLED, null);
        log.info("Courier {} cancelled shipment {}. Terminal state reached.", courierId, shipmentId);

        return fetchAndMap(shipmentId);
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse acceptShipment(UUID shipmentId) {
        verifyCourierOwnership(shipmentId);
        transitionTo(shipmentId, ShipmentStatus.ACCEPTED, null);
        log.info("Shipment {} accepted", shipmentId);
        return fetchAndMap(shipmentId);
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse pickupShipment(UUID shipmentId) {
        verifyCourierOwnership(shipmentId);
        transitionTo(shipmentId, ShipmentStatus.PICKED_UP, null);
        log.info("Shipment {} picked up", shipmentId);
        return fetchAndMap(shipmentId);
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse transitShipment(UUID shipmentId) {
        verifyCourierOwnership(shipmentId);
        transitionTo(shipmentId, ShipmentStatus.IN_TRANSIT, null);
        log.info("Shipment {} in transit", shipmentId);
        return fetchAndMap(shipmentId);
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse deliverShipment(UUID shipmentId) {
        verifyCourierOwnership(shipmentId);
        transitionTo(shipmentId, ShipmentStatus.DELIVERED, null);
        log.info("Shipment {} delivered", shipmentId);
        return fetchAndMap(shipmentId);
    }

    @Transactional
    public ShipmentDtos.ShipmentResponse backToPreviousState(UUID shipmentId) {
        verifyCourierOwnership(shipmentId);
        Record shipment = findShipmentOrThrow(shipmentId);
        ShipmentStatus currentStatus = ShipmentStatus.valueOf(shipment.get("status", String.class));

        ShipmentStatus previousStatus = switch (currentStatus) {
            case ACCEPTED -> ShipmentStatus.ASSIGNED;
            case PICKED_UP -> ShipmentStatus.ACCEPTED;
            case IN_TRANSIT -> ShipmentStatus.PICKED_UP;
            case DELIVERED -> ShipmentStatus.IN_TRANSIT;
            default -> throw ShipmentProblems.cannotRewindStatus(currentStatus);
        };

        transitionTo(shipmentId, previousStatus, null);
        log.info("Shipment {} moved back from {} to {}", shipmentId, currentStatus, previousStatus);
        return fetchAndMap(shipmentId);
    }

    private void transitionTo(UUID shipmentId, ShipmentStatus nextStatus, UUID newCourierId) {
        Record shipment = findShipmentOrThrow(shipmentId);
        ShipmentStatus currentStatus = ShipmentStatus.valueOf(shipment.get("status", String.class));

        if (!currentStatus.canTransitionTo(nextStatus)) {
            ShipmentStatus required = nextStatus.getRequiredPreviousState();
            String message = String.format("Cannot transition from %s to %s.", currentStatus, nextStatus);
            if (required != null) {
                message += String.format(" Please go back to %s first.", required);
            }
            log.warn(
                    "Invalid shipment transition shipmentId={} from={} to={} requiredPrevious={}",
                    shipmentId,
                    currentStatus,
                    nextStatus,
                    required);
            throw ShipmentProblems.invalidStateTransition(message, currentStatus, nextStatus);
        }

        log.debug(
                "Shipment transition shipmentId={} {} -> {} courierIdParam={}",
                shipmentId,
                currentStatus,
                nextStatus,
                newCourierId);

        int version = shipment.get("version", Integer.class);
        UUID courierId = newCourierId != null ? newCourierId : shipment.get("courier_id", UUID.class);

        if (nextStatus == ShipmentStatus.CANCELLED || nextStatus == ShipmentStatus.FAILED) {
            courierId = null;
        }

        String updateSql = "update shipment set status = ?, courier_id = ?, version = ? ";
        if (nextStatus == ShipmentStatus.ASSIGNED && newCourierId != null) {
            updateSql += ", assigned_at = now() ";
            dsl.execute(
                    "insert into shipment_assignment_attempt (shipment_id, courier_id) values (?, ?) on conflict do nothing",
                    shipmentId, newCourierId);
        } else if (nextStatus == ShipmentStatus.DELIVERED) {
            updateSql += ", delivered_at = now() ";
        }
        updateSql += "where id = ?";

        dsl.execute(updateSql, nextStatus.name(), courierId, version + 1, shipmentId);
        UUID persistedCustomerId = shipment.get("customer_id", UUID.class);
        publishShipmentUpdated(
                shipmentId,
                shipment.get("order_id", UUID.class),
                courierId,
                nextStatus.name(),
                persistedCustomerId);
    }

    private void verifyCourierOwnership(UUID shipmentId) {
        UUID courierId = security.requireCourierEntityId();
        Record shipment = findShipmentOrThrow(shipmentId);
        if (!courierId.equals(shipment.get("courier_id", UUID.class))) {
            log.warn(
                    "Courier action denied: shipmentId={} actingCourierId={} assignedCourierId={}",
                    shipmentId,
                    courierId,
                    shipment.get("courier_id", UUID.class));
            throw ShipmentProblems.notAssignedToCourier(shipmentId);
        }
    }

    private Record findShipmentOrThrow(UUID shipmentId) {
        Record record = dsl.fetchOne("select * from shipment where id = ?", shipmentId);
        if (record == null) {
            log.debug("Shipment not found by id shipmentId={}", shipmentId);
            throw ShipmentProblems.shipmentNotFound(shipmentId);
        }
        return record;
    }

    @SneakyThrows
    private void publishShipmentUpdated(
            UUID shipmentId, UUID orderId, UUID courierId, String status, UUID customerId) {
        UUID courierUserId = null;
        if (courierId != null) {
            Record courierRow = dsl.fetchOne("select user_id from courier where id = ?", courierId);
            if (courierRow != null) {
                courierUserId = courierRow.get("user_id", UUID.class);
            }
        }
        Events.ShipmentUpdated event = Events.ShipmentUpdated.builder()
                .eventId(UUID.randomUUID())
                .shipmentId(shipmentId)
                .orderId(orderId)
                .customerId(customerId)
                .courierId(courierId)
                .courierUserId(courierUserId)
                .status(status)
                .occurredAt(OffsetDateTime.now())
                .build();

        String payload = objectMapper.writeValueAsString(event);
        dsl.execute(
                "insert into shipment_outbox (event_id, aggregate_id, event_type, payload, published, created_at) "
                        + "values (?::uuid, ?::uuid, 'shipment.updated', ?::jsonb, false, now())",
                event.getEventId(), shipmentId, payload);
    }

    private ShipmentDtos.ShipmentResponse fetchAndMap(UUID shipmentId) {
        Record r = dsl.fetchOne("select * from shipment where id = ?", shipmentId);
        return r != null ? mapToResponse(r) : null;
    }

    private ShipmentDtos.ShipmentResponse mapToResponse(Record r) {
        return ShipmentDtos.ShipmentResponse.builder()
                .id(r.get("id", UUID.class))
                .orderId(r.get("order_id", UUID.class))
                .courierId(r.get("courier_id", UUID.class))
                .status(r.get("status", String.class))
                .assignedAt(r.get("assigned_at", OffsetDateTime.class))
                .deliveredAt(r.get("delivered_at", OffsetDateTime.class))
                .version(r.get("version", Integer.class))
                .createdAt(r.get("created_at", OffsetDateTime.class))
                .build();
    }
}
