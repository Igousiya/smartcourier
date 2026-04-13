package org.sc.shipmentservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ShipmentDtos {

    @Data
    @Builder
    public static class ShipmentResponse {
        private UUID id;
        private UUID orderId;
        private UUID courierId;
        private String status;
        private OffsetDateTime assignedAt;
        private OffsetDateTime deliveredAt;
        private Integer version;
        private OffsetDateTime createdAt;
    }

    @Data
    @Builder
    public static class CourierResponse {
        private UUID id;
        private UUID userId;
        private String name;
        private String phone;
        private OffsetDateTime createdAt;
    }

    @Data
    @Builder
    public static class PageResponse<T> {
        private List<T> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
