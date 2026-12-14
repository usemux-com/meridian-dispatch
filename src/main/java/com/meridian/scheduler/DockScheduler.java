package com.meridian.scheduler;

import com.meridian.inventory.DockSlotAllocator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class DockScheduler implements AutoCloseable {
    public static final class DockClaimRequest {
        private final String warehouseId;
        private final int dockNumber;
        private final String windowSlot;
        private final String tenantId;
        private final String shipmentId;
        private final int priorityWeight;

        public DockClaimRequest(
                String warehouseId,
                int dockNumber,
                String windowSlot,
                String tenantId,
                String shipmentId,
                int priorityWeight) {
            this.warehouseId = Objects.requireNonNull(warehouseId, "warehouseId");
            this.dockNumber = dockNumber;
            this.windowSlot = Objects.requireNonNull(windowSlot, "windowSlot");
            this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
            this.shipmentId = Objects.requireNonNull(shipmentId, "shipmentId");
            this.priorityWeight = priorityWeight;
        }

        public String dockKey() {
            return DockSlotAllocator.formatDockKey(warehouseId, dockNumber, windowSlot);
        }

        public String tenantId() {
            return tenantId;
        }

        public String shipmentId() {
            return shipmentId;
        }

        public int priorityWeight() {
            return priorityWeight;
        }
    }

    private final DockSlotAllocator allocator;
    private final ExecutorService pool;

    public DockScheduler(DockSlotAllocator allocator, int threads) {
        this.allocator = Objects.requireNonNull(allocator, "allocator");
        if (threads < 1 || threads > 32) {
            throw new IllegalArgumentException("threads out of bounds: " + threads);
        }
        this.pool = Executors.newFixedThreadPool(threads);
    }

    public List<String> scheduleConcurrentClaims(List<DockClaimRequest> requests)
            throws InterruptedException {
        Objects.requireNonNull(requests, "requests");
        List<Callable<String>> tasks = new ArrayList<>(requests.size());
        Instant now = Instant.now();
        for (DockClaimRequest req : requests) {
            tasks.add(() -> {
                boolean claimed = allocator.claimSlot(
                        req.dockKey(),
                        req.tenantId(),
                        req.shipmentId(),
                        now,
                        req.priorityWeight());
                return claimed ? req.shipmentId() : null;
            });
        }
        List<Future<String>> futures = pool.invokeAll(tasks);
        List<String> winners = new ArrayList<>();
        for (Future<String> future : futures) {
            try {
                String shipmentId = future.get();
                if (shipmentId != null) {
                    winners.add(shipmentId);
                }
            } catch (ExecutionException ex) {
                throw new IllegalStateException("Dock claim worker failed", ex.getCause());
            }
        }
        return Collections.unmodifiableList(winners);
    }

    @Override
    public void close() {
        pool.shutdownNow();
    }
}
