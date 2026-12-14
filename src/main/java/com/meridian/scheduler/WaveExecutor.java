package com.meridian.scheduler;

import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.cache.RoutePlanCache.RoutePlan;
import com.meridian.config.CarrierTier;
import com.meridian.config.DispatchConfig;
import com.meridian.config.TenantLimits;
import com.meridian.inventory.StockAllocator;
import com.meridian.inventory.StockKey;
import com.meridian.metrics.DispatchMetrics;
import com.meridian.routing.CarrierSelector;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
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

public final class WaveExecutor implements AutoCloseable {
    public static final class WaveOrder {
        private final String trackingNumber;
        private final String warehouseId;
        private final String sku;
        private final int quantity;
        private final String originZone;
        private final String destinationZone;
        private final CarrierTier requestedTier;

        public WaveOrder(
                String trackingNumber,
                String warehouseId,
                String sku,
                int quantity,
                String originZone,
                String destinationZone,
                CarrierTier requestedTier) {
            this.trackingNumber = Objects.requireNonNull(trackingNumber, "trackingNumber");
            this.warehouseId = Objects.requireNonNull(warehouseId, "warehouseId");
            this.sku = Objects.requireNonNull(sku, "sku");
            this.quantity = quantity;
            this.originZone = Objects.requireNonNull(originZone, "originZone");
            this.destinationZone = Objects.requireNonNull(destinationZone, "destinationZone");
            this.requestedTier = Objects.requireNonNull(requestedTier, "requestedTier");
        }

        public String trackingNumber() {
            return trackingNumber;
        }

        public String warehouseId() {
            return warehouseId;
        }

        public String sku() {
            return sku;
        }

        public int quantity() {
            return quantity;
        }

        public String originZone() {
            return originZone;
        }

        public String destinationZone() {
            return destinationZone;
        }

        public CarrierTier requestedTier() {
            return requestedTier;
        }
    }

    public static final class WaveSummary {
        private final List<ShipmentRecord> allocated;
        private final List<String> rejectedTrackingNumbers;

        public WaveSummary(List<ShipmentRecord> allocated, List<String> rejectedTrackingNumbers) {
            this.allocated = Collections.unmodifiableList(new ArrayList<>(allocated));
            this.rejectedTrackingNumbers =
                    Collections.unmodifiableList(new ArrayList<>(rejectedTrackingNumbers));
        }

        public List<ShipmentRecord> allocated() {
            return allocated;
        }

        public List<String> rejectedTrackingNumbers() {
            return rejectedTrackingNumbers;
        }
    }

    private final DispatchConfig config;
    private final StockAllocator stockAllocator;
    private final CarrierSelector carrierSelector;
    private final ShipmentRepository repository;
    private final SlaDeadlineCalculator slaCalculator;
    private final DispatchMetrics metrics;
    private final ExecutorService executor;

    public WaveExecutor(
            DispatchConfig config,
            StockAllocator stockAllocator,
            CarrierSelector carrierSelector,
            ShipmentRepository repository,
            SlaDeadlineCalculator slaCalculator,
            DispatchMetrics metrics) {
        this.config = Objects.requireNonNull(config, "config");
        this.stockAllocator = Objects.requireNonNull(stockAllocator, "stockAllocator");
        this.carrierSelector = Objects.requireNonNull(carrierSelector, "carrierSelector");
        this.repository = Objects.requireNonNull(repository, "repository");
        this.slaCalculator = Objects.requireNonNull(slaCalculator, "slaCalculator");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
        this.executor = Executors.newFixedThreadPool(config.workerThreads());
    }

    public WaveSummary executeWave(AuthContext ctx, List<WaveOrder> orders)
            throws InterruptedException {
        Objects.requireNonNull(ctx, "ctx");
        Objects.requireNonNull(orders, "orders");
        TenantGuard.validateTenantId(ctx.tenantId());
        TenantLimits limits = config.limitsFor(ctx.tenantId());
        if (orders.size() > limits.maxBatchSize()) {
            throw new IllegalArgumentException(
                    "Wave batch size " + orders.size() + " exceeds tenant cap " + limits.maxBatchSize());
        }

        List<Callable<ShipmentRecord>> tasks = new ArrayList<>(orders.size());
        for (WaveOrder order : orders) {
            tasks.add(() -> processOrder(ctx, limits, order));
        }

        List<Future<ShipmentRecord>> futures = executor.invokeAll(tasks);
        List<ShipmentRecord> allocated = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        for (int i = 0; i < futures.size(); i++) {
            try {
                ShipmentRecord rec = futures.get(i).get();
                if (rec != null) {
                    allocated.add(rec);
                } else {
                    rejected.add(orders.get(i).trackingNumber());
                }
            } catch (ExecutionException ex) {
                throw new IllegalStateException("Wave worker failed", ex.getCause());
            }
        }
        return new WaveSummary(allocated, rejected);
    }

    private ShipmentRecord processOrder(AuthContext ctx, TenantLimits limits, WaveOrder order) {
        StockKey key = new StockKey(ctx.tenantId(), order.warehouseId(), order.sku());
        if (!stockAllocator.reserveUnits(key, order.quantity())) {
            metrics.recordReservationRejected();
            return null;
        }
        metrics.recordReservationSuccess();
        try {
            RoutePlan plan = carrierSelector.selectPlan(
                    ctx.tenantId(),
                    order.originZone(),
                    order.destinationZone(),
                    order.sku(),
                    order.quantity(),
                    order.requestedTier());
            Instant now = Instant.now();
            long expiryMs =
                    slaCalculator.computeRetentionExpiryEpochMs(now.toEpochMilli(), limits.retentionDays());
            ShipmentRecord record = new ShipmentRecord(
                    order.trackingNumber(),
                    ctx.tenantId(),
                    order.warehouseId(),
                    order.sku(),
                    order.quantity(),
                    order.originZone(),
                    order.destinationZone(),
                    plan.tier(),
                    plan.carrierCode(),
                    "WAVE_READY",
                    now,
                    Instant.ofEpochMilli(expiryMs));
            repository.save(record);
            stockAllocator.commitReserved(key, order.quantity());
            metrics.recordShipmentDispatched(ctx.tenantId());
            return record;
        } catch (RuntimeException ex) {
            stockAllocator.releaseUnits(key, order.quantity());
            throw ex;
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
