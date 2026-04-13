package org.sc.orderservice.service;

import lombok.RequiredArgsConstructor;
import org.jooq.DSLContext;
import org.sc.orderservice.jooq.tables.records.CustomersRecord;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.sc.orderservice.jooq.Tables.CUSTOMERS;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final DSLContext dsl;

    public void upsertCustomer(UUID id, String email, String name) {
        dsl.insertInto(CUSTOMERS)
                .set(CUSTOMERS.ID, id)
                .set(CUSTOMERS.EMAIL, email)
                .set(CUSTOMERS.NAME, name)
                .set(CUSTOMERS.CREATED_AT, OffsetDateTime.now())
                .onDuplicateKeyUpdate()
                .set(CUSTOMERS.EMAIL, email)
                .set(CUSTOMERS.NAME, name)
                .execute();
    }

    public UUID getCustomerIdByEmail(String email) {
        return dsl.select(CUSTOMERS.ID)
                .from(CUSTOMERS)
                .where(CUSTOMERS.EMAIL.eq(email))
                .fetchOneInto(UUID.class);
    }

    public boolean customerExists(UUID id) {

        return dsl.fetchExists(
                dsl.selectFrom(CUSTOMERS)
                        .where(CUSTOMERS.ID.eq(id))
        );
    }
}
