package org.sc.orderservice.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PricingSyncCoordinator {

    private final Map<UUID, CompletableFuture<Void>> waiters = new ConcurrentHashMap<>();

    public CompletableFuture<Void> waitForPricing(UUID orderId) {
        return waiters.computeIfAbsent(orderId, k -> new CompletableFuture<>());
    }

    public void pricingReceived(UUID orderId) {
        CompletableFuture<Void> waiter = waiters.remove(orderId);
        if (waiter != null) {
            waiter.complete(null);
        }
    }

    public void cancelWaiter(UUID orderId) {
        waiters.remove(orderId);
    }
}
