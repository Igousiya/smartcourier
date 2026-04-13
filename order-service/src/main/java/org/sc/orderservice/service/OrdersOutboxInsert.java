package org.sc.orderservice.service;

import org.jooq.DSLContext;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Inserts into {@code orders_outbox} with {@code payload} bound as PostgreSQL {@code jsonb}.
 * <p>
 * jOOQ codegen from the H2 DDL file types {@code payload} as {@code CLOB}/{@code String}, so
 * {@code UpdatableRecord#store()} sends a {@code varchar} bind — Postgres rejects that for a
 * {@code jsonb} column. Plain {@code DSLContext#query(String, Object...)} often binds every value as
 * {@code varchar}; PostgreSQL then rejects UUID / boolean / timestamptz columns unless each bind is
 * explicitly cast in SQL.
 */
final class OrdersOutboxInsert {

    private static final String INSERT_OUTBOX =
            "insert into orders_outbox (event_id, aggregate_id, event_type, payload, published, created_at) "
                    + "values (cast(? as uuid), cast(? as uuid), ?, cast(? as jsonb), cast(? as boolean), cast(? as timestamptz))";

    private OrdersOutboxInsert() {
    }

    static void insert(
            DSLContext dsl,
            UUID eventId,
            UUID aggregateId,
            String eventType,
            String payloadJson,
            OffsetDateTime createdAt) {
        dsl.query(INSERT_OUTBOX, eventId, aggregateId, eventType, payloadJson, false, createdAt).execute();
    }
}
