package org.sc.orderservice.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CustomerSyncCoordinator {

    private final Map<UUID, CompletableFuture<Void>> waiters = new ConcurrentHashMap<>();

    public CompletableFuture<Void> waitForCustomer(UUID userId) {
        return waiters.computeIfAbsent(userId, k -> new CompletableFuture<>());
    }

    public void customerUpserted(UUID userId) {
        CompletableFuture<Void> waiter = waiters.remove(userId);
        if (waiter != null) {
            waiter.complete(null);
        }
    }

    public void cancelWaiter(UUID userId) {
        waiters.remove(userId);
    }
}
