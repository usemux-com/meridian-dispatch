package com.meridian.metrics;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

public final class DispatchMetrics {
    private final AtomicLong reservationsSucceeded = new AtomicLong();
    private final AtomicLong reservationsRejected = new AtomicLong();
    private final AtomicLong shipmentsDispatched = new AtomicLong();
    private final AtomicLong archivesExported = new AtomicLong();
    private final AtomicLong auditEventsEncoded = new AtomicLong();
    private final ConcurrentHashMap<String, LongAdder> dispatchesByTenant = new ConcurrentHashMap<>();

    public void recordReservationSuccess() {
        reservationsSucceeded.incrementAndGet();
    }

    public void recordReservationRejected() {
        reservationsRejected.incrementAndGet();
    }

    public void recordShipmentDispatched(String tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        shipmentsDispatched.incrementAndGet();
        dispatchesByTenant.computeIfAbsent(tenantId, k -> new LongAdder()).increment();
    }

    public void recordArchiveExported(int rowCount) {
        if (rowCount > 0) {
            archivesExported.addAndGet(rowCount);
        }
    }

    public void recordAuditEncoded() {
        auditEventsEncoded.incrementAndGet();
    }

    public long reservationsSucceeded() {
        return reservationsSucceeded.get();
    }

    public long reservationsRejected() {
        return reservationsRejected.get();
    }

    public long shipmentsDispatched() {
        return shipmentsDispatched.get();
    }

    public long archivesExported() {
        return archivesExported.get();
    }

    public long auditEventsEncoded() {
        return auditEventsEncoded.get();
    }

    public long dispatchesForTenant(String tenantId) {
        LongAdder adder = dispatchesByTenant.get(tenantId);
        return adder == null ? 0L : adder.sum();
    }
}
