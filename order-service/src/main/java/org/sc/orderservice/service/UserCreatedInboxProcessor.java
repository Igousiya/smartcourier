package org.sc.orderservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record4;
import org.jooq.Table;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.table;

@Slf4j
@RequiredArgsConstructor
@Service
public class UserCreatedInboxProcessor {

    private final DSLContext dsl;
    private final CustomerService customerService;
    private final CustomerSyncCoordinator customerSyncCoordinator;

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void processInbox() {
        var inboxTable = org.sc.orderservice.jooq.Tables.USER_CREATED_INBOX;

        org.jooq.Result<? extends org.jooq.Record> rows = dsl
                .select(inboxTable.EVENT_ID, inboxTable.USER_ID, inboxTable.EMAIL, inboxTable.FULL_NAME)
                .from(inboxTable)
                .where(inboxTable.CONSUMED_AT.isNull())
                .limit(50)
                .fetch();

        if (rows.isEmpty()) {
            return;
        }

        Set<UUID> signaledUserIds = new HashSet<>();
        OffsetDateTime now = OffsetDateTime.now();

        for (org.jooq.Record row : rows) {
            UUID eventId = row.get(inboxTable.EVENT_ID);
            UUID userId = row.get(inboxTable.USER_ID);
            String email = row.get(inboxTable.EMAIL);
            String fullName = row.get(inboxTable.FULL_NAME);

            // Upsert customer deterministically (idempotent)
            customerService.upsertCustomer(userId, email, fullName);

            // Mark inbox message as consumed
            dsl.update(inboxTable)
                    .set(inboxTable.CONSUMED_AT, now)
                    .where(inboxTable.EVENT_ID.eq(eventId))
                    .execute();

            signaledUserIds.add(userId);
        }

        // Ensure the waiting order request unblocks only after the DB commit.
        if (!signaledUserIds.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    for (UUID userId : signaledUserIds) {
                        customerSyncCoordinator.customerUpserted(userId);
                    }
                }
            });
        } else {
            for (UUID userId : signaledUserIds) {
                customerSyncCoordinator.customerUpserted(userId);
            }
        }
    }
}
