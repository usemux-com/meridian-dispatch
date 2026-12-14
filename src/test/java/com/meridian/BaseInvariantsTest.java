package com.meridian;

import com.meridian.api.DispatchController;
import com.meridian.api.PackingSlipHandler;
import com.meridian.api.ShipmentSearchService;
import com.meridian.auth.AccessRole;
import com.meridian.auth.AuthContext;
import com.meridian.cache.RoutePlanCache;
import com.meridian.cache.RoutePlanCache.RoutePlan;
import com.meridian.cache.TenantCacheStats;
import com.meridian.config.CarrierTier;
import com.meridian.config.DispatchConfig;
import com.meridian.inventory.DockSlotAllocator;
import com.meridian.inventory.SkuCatalog;
import com.meridian.inventory.StockAllocator;
import com.meridian.inventory.StockKey;
import com.meridian.metrics.AuditLogEncoder;
import com.meridian.metrics.DispatchMetrics;
import com.meridian.routing.ArrivalTimeFormatter;
import com.meridian.routing.CarrierSelector;
import com.meridian.routing.ColdChainRouteKey;
import com.meridian.routing.ManifestLabelFormatter;
import com.meridian.routing.RouteKey;
import com.meridian.routing.ZoneMatrixLoader;
import com.meridian.scheduler.DispatchWorkerPool;
import com.meridian.scheduler.DispatchWorkerPool.FormattedManifest;
import com.meridian.scheduler.DockScheduler;
import com.meridian.scheduler.DockScheduler.DockClaimRequest;
import com.meridian.scheduler.NightlyExportTask;
import com.meridian.scheduler.ReconciliationJob;
import com.meridian.scheduler.ReconciliationJob.ReconciliationReport;
import com.meridian.scheduler.SlaDeadlineCalculator;
import com.meridian.scheduler.SlaDeadlineCalculator.DeadlineAssessment;
import com.meridian.scheduler.WaveExecutor;
import com.meridian.scheduler.WaveExecutor.WaveOrder;
import com.meridian.scheduler.WaveExecutor.WaveSummary;
import com.meridian.storage.ArchiveExporter;
import com.meridian.storage.DocumentStore;
import com.meridian.storage.LabelTemplateStore;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class BaseInvariantsTest {
    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("meridian-dispatch-test-");
        DispatchConfig config = DispatchConfig.defaultConfig(tempRoot);

        testStockAllocationConcurrencyAndNoOversell(config);
        testRoutePlanCacheAndColdChainEquality(config);
        testDocumentStorePathConfinement(config);
        testShipmentSearchTenantIsolationAndReconciliation();
        testSlaDeadlineCalculatorRetentionAndHolidays();
        testManifestAndArrivalTimeFormattingConcurrency();
        testDockSlotAllocatorConcurrency();
        testArchiveExporterTemplatesAndAuditLog(config);

        System.out.println("BaseInvariantsTest: all 8 invariant suites passed.");
    }

    private static void testStockAllocationConcurrencyAndNoOversell(DispatchConfig config)
            throws Exception {
        StockAllocator allocator = new StockAllocator();
        StockKey key = new StockKey("tenant-alpha", "WH-EAST-1", "SKU-BOX-100");
        allocator.seedStock(key, 20);

        ZoneMatrixLoader matrixLoader = new ZoneMatrixLoader();
        RoutePlanCache cache = new RoutePlanCache(config, new TenantCacheStats());
        CarrierSelector selector =
                new CarrierSelector(matrixLoader, cache, SkuCatalog.withDefaultCatalog(), config);
        ShipmentRepository repo = new ShipmentRepository();
        SlaDeadlineCalculator sla = new SlaDeadlineCalculator();
        DispatchMetrics metrics = new DispatchMetrics();

        List<WaveOrder> orders = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            orders.add(new WaveOrder(
                    "TRK-WAVE-" + i,
                    "WH-EAST-1",
                    "SKU-BOX-100",
                    1,
                    "Z1",
                    "Z2",
                    CarrierTier.STANDARD));
        }

        AuthContext ctx = AuthContext.forTenant("tenant-alpha", "op-1", AccessRole.DISPATCHER);
        try (WaveExecutor waveExecutor =
                new WaveExecutor(config, allocator, selector, repo, sla, metrics)) {
            WaveSummary summary = waveExecutor.executeWave(ctx, orders);
            assert summary.allocated().size() == 20
                    : "Expected exactly 20 allocations, got " + summary.allocated().size();
            assert summary.rejectedTrackingNumbers().size() == 40
                    : "Expected 40 rejections, got " + summary.rejectedTrackingNumbers().size();
            assert allocator.getAvailable(key) == 0 : "Available stock should be 0";
            assert allocator.getReserved(key) == 0 : "Committed reservations should leave 0 reserved";
        }

        DispatchController controller = new DispatchController(
                config, allocator, selector, repo, sla, new AuditLogEncoder(), metrics);
        allocator.seedStock(key, 3);
        Optional<ShipmentRecord> dispatched = controller.submitDispatch(
                ctx, "TRK-CTRL-1", "WH-EAST-1", "SKU-BOX-100", 3, "Z1", "Z2", CarrierTier.EXPRESS);
        assert dispatched.isPresent() : "Controller dispatch should succeed for 3 seeded units";
        assert allocator.getAvailable(key) == 0 : "Stock must drop to 0 after controller dispatch";
    }

    private static void testRoutePlanCacheAndColdChainEquality(DispatchConfig config) {
        TenantCacheStats stats = new TenantCacheStats();
        RoutePlanCache cache = new RoutePlanCache(config, stats);
        ZoneMatrixLoader loader = new ZoneMatrixLoader();
        CarrierSelector selector =
                new CarrierSelector(loader, cache, SkuCatalog.withDefaultCatalog(), config);

        RoutePlan first = selector.selectPlan(
                "tenant-alpha", "Z1", "Z2", "SKU-VAX-301", 2, CarrierTier.COLD_CHAIN_PRIORITY);
        RoutePlan second = selector.selectPlan(
                "tenant-alpha", "Z1", "Z2", "SKU-VAX-301", 2, CarrierTier.COLD_CHAIN_PRIORITY);

        assert first.carrierCode().equals("CRYO-LINE") : "Expected CRYO-LINE carrier";
        assert first.carrierCode().equals(second.carrierCode()) : "Cached plan mismatch";
        assert cache.coldChainEntryCount() == 1
                : "Expected 1 cold-chain cache entry, got " + cache.coldChainEntryCount();
        assert stats.hits("tenant-alpha") == 1 : "Expected 1 cache hit";
        assert stats.misses("tenant-alpha") == 1 : "Expected 1 cache miss";

        ColdChainRouteKey k1 = new ColdChainRouteKey(
                new RouteKey("tenant-alpha", "Z1", "Z2", CarrierTier.COLD_CHAIN_PRIORITY), 2);
        ColdChainRouteKey k2 = new ColdChainRouteKey(
                new RouteKey("tenant-alpha", "Z1", "Z2", CarrierTier.COLD_CHAIN_PRIORITY), 2);
        assert k1.equals(k2) && k1.hashCode() == k2.hashCode()
                : "ColdChainRouteKey equals/hashCode contract violated";
    }

    private static void testDocumentStorePathConfinement(DispatchConfig config) throws Exception {
        DocumentStore store = new DocumentStore(config.documentRoot());
        PackingSlipHandler handler = new PackingSlipHandler(store, config);

        AuthContext alpha = AuthContext.forTenant("tenant-alpha", "alice", AccessRole.OPERATOR);
        AuthContext beta = AuthContext.forTenant("tenant-beta", "bob", AccessRole.OPERATOR);

        handler.uploadPackingSlip(alpha, "slip-100.txt", "ALPHA-SLIP".getBytes(StandardCharsets.UTF_8));
        handler.uploadPackingSlip(beta, "secret-beta.txt", "BETA-PRIVATE".getBytes(StandardCharsets.UTF_8));

        String readBack = new String(handler.downloadPackingSlip(alpha, "slip-100.txt"), StandardCharsets.UTF_8);
        assert readBack.equals("ALPHA-SLIP") : "Unexpected slip content: " + readBack;

        boolean blocked = false;
        try {
            handler.downloadPackingSlip(alpha, "../tenant-beta/secret-beta.txt");
        } catch (SecurityException | IllegalArgumentException expected) {
            blocked = true;
        }
        assert blocked : "Cross-tenant path traversal must be rejected";
    }

    private static void testShipmentSearchTenantIsolationAndReconciliation() {
        ShipmentRepository repo = new ShipmentRepository();
        Instant now = Instant.parse("2026-06-15T12:00:00Z");
        Instant exp = now.plusSeconds(30L * 86_400L);
        repo.save(new ShipmentRecord(
                "TRK-ALPHA-1", "tenant-alpha", "WH-1", "SKU-BOX-100", 2,
                "Z1", "Z2", CarrierTier.STANDARD, "ATLAS-PARCEL", "ALLOCATED", now, exp));
        repo.save(new ShipmentRecord(
                "TRK-BETA-1", "tenant-beta", "WH-1", "SKU-BOX-100", 1,
                "Z1", "Z3", CarrierTier.EXPRESS, "AERO-EXPRESS", "ALLOCATED", now, exp));

        ShipmentSearchService search = new ShipmentSearchService(repo);
        AuthContext alpha = AuthContext.forTenant("tenant-alpha", "alice", AccessRole.OPERATOR);
        assert search.findByTrackingNumber(alpha, "TRK-ALPHA-1").isPresent()
                : "Tenant must find own shipment";
        assert search.findByTrackingNumber(alpha, "TRK-BETA-1").isEmpty()
                : "Tenant must not see another tenant's shipment";

        ReconciliationJob recon = new ReconciliationJob(repo);
        AuthContext sys = AuthContext.systemReconciler("recon-daemon");
        ReconciliationReport report = recon.reconcileCarrierScans(
                sys, Map.of("TRK-ALPHA-1", "IN_TRANSIT", "TRK-BETA-1", "DELIVERED", "TRK-NONE", "LOST"));
        assert report.matchedCount() == 2 : "Expected 2 matched scans";
        assert report.updatedCount() == 2 : "Expected 2 updated shipments";
        assert report.unmatchedTrackingNumbers().size() == 1 : "Expected 1 unmatched scan";
    }

    private static void testSlaDeadlineCalculatorRetentionAndHolidays() {
        SlaDeadlineCalculator calc = new SlaDeadlineCalculator();
        long createdMs = Instant.parse("2026-06-01T00:00:00Z").toEpochMilli();

        long retention30 = calc.computeRetentionWindowMs(30);
        assert retention30 == 30L * 24L * 60L * 60L * 1000L
                : "30-day retention ms overflowed: " + retention30;

        long expiry90 = calc.computeRetentionExpiryEpochMs(createdMs, 90);
        assert expiry90 > createdMs : "90-day expiry must be strictly after creation";
        assert !calc.isArchiveRecordExpired(createdMs, 30, createdMs + 86_400_000L)
                : "1-day-old shipment must not be expired under 30-day retention";

        assert calc.isHoliday("US-EAST", LocalDate.of(2026, 7, 4))
                : "July 4 must be recognized as US holiday";

        DeadlineAssessment assessment = calc.assessDispatchSla(
                "US-EAST", "Z1", "Z2", CarrierTier.EXPRESS, false,
                Instant.parse("2026-07-04T15:00:00Z"));
        assert assessment.holidayShifted() : "Order received on holiday should shift dispatch";
        assert assessment.commitDeadlineUtc().isAfter(assessment.dispatchCutoffUtc())
                : "Commit deadline must follow dispatch cutoff";
    }

    private static void testManifestAndArrivalTimeFormattingConcurrency() throws Exception {
        ManifestLabelFormatter manifestFormatter = new ManifestLabelFormatter();
        ArrivalTimeFormatter arrivalFormatter = new ArrivalTimeFormatter();
        AuditLogEncoder auditEncoder = new AuditLogEncoder();
        DispatchMetrics metrics = new DispatchMetrics();

        List<ShipmentRecord> batch = new ArrayList<>();
        Instant base = Instant.parse("2026-08-10T09:15:30Z");
        for (int i = 0; i < 40; i++) {
            Instant ts = base.plusSeconds(i * 3600L);
            batch.add(new ShipmentRecord(
                    "TRK-FMT-" + i,
                    "tenant-alpha",
                    "WH-1",
                    "SKU-BOX-100",
                    1,
                    "Z1",
                    "Z2",
                    CarrierTier.STANDARD,
                    "ATLAS-PARCEL",
                    "ALLOCATED",
                    ts,
                    ts.plusSeconds(30L * 86_400L)));
        }

        AuthContext ctx = AuthContext.forTenant("tenant-alpha", "worker", AccessRole.DISPATCHER);
        try (DispatchWorkerPool pool = new DispatchWorkerPool(
                8, manifestFormatter, arrivalFormatter, auditEncoder, metrics)) {
            List<FormattedManifest> outputs = pool.renderBatch(ctx, batch, ZoneOffset.UTC);
            assert outputs.size() == 40 : "Expected 40 formatted manifests";
            for (int i = 0; i < outputs.size(); i++) {
                String expectedTs = manifestFormatter.formatDispatchDate(
                        java.util.Date.from(batch.get(i).createdAt()));
                assert outputs.get(i).manifestLine().endsWith("|TS=" + expectedTs)
                        : "Corrupted manifest timestamp for index " + i + ": " + outputs.get(i).manifestLine();
                assert outputs.get(i).arrivalWindow().contains(" .. ")
                        : "Arrival window missing delimiter";
                assert outputs.get(i).auditEntry().contains("tracking=TRK-FMT-" + i)
                        : "Audit entry missing tracking number";
            }
        }
    }

    private static void testDockSlotAllocatorConcurrency() throws Exception {
        DockSlotAllocator allocator = new DockSlotAllocator();
        List<DockClaimRequest> requests = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            requests.add(new DockClaimRequest(
                    "WH-EAST-1", 4, "10:00-11:00", "tenant-alpha", "SHP-DOCK-" + i, 20));
        }
        try (DockScheduler scheduler = new DockScheduler(allocator, 8)) {
            List<String> winners = scheduler.scheduleConcurrentClaims(requests);
            assert winners.size() == 1
                    : "Exactly one shipment should claim a contested dock slot, got " + winners.size();
            assert allocator.activeSlotCountForTenant("tenant-alpha") == 1
                    : "Tenant should hold exactly 1 dock slot";
        }
    }

    private static void testArchiveExporterTemplatesAndAuditLog(DispatchConfig config)
            throws Exception {
        ShipmentRepository repo = new ShipmentRepository();
        Instant now = Instant.parse("2026-09-01T10:00:00Z");
        repo.save(new ShipmentRecord(
                "TRK-ARC-1", "tenant-alpha", "WH-1", "SKU-BOX-100", 5,
                "Z1", "Z2", CarrierTier.ECONOMY, "MERIDIAN-GROUND", "DELIVERED",
                now, now.plusSeconds(30L * 86_400L)));

        ArchiveExporter exporter = new ArchiveExporter(config.archiveRoot());
        DispatchMetrics metrics = new DispatchMetrics();
        NightlyExportTask nightly = new NightlyExportTask(config, repo, exporter, metrics);
        AuthContext sys = AuthContext.systemReconciler("nightly-cron");
        Map<String, Integer> exported = nightly.runNightlyCycle(sys, "2026-09-01");
        assert exported.get("tenant-alpha") == 1 : "Expected 1 exported row for tenant-alpha";
        assert exported.get("tenant-beta") == 0 : "Expected 0 exported rows for idle tenant-beta";

        LabelTemplateStore templateStore = new LabelTemplateStore(config.templateRoot());
        templateStore.writeTemplate("tenant-alpha", "thermal-4x6.zpl", "^XA^FO20,20^FD{{TRACKING}}^FS^XZ");
        AuthContext alpha = AuthContext.forTenant("tenant-alpha", "alice", AccessRole.OPERATOR);
        String tpl = templateStore.readTemplate(alpha, "thermal-4x6.zpl");
        assert tpl.contains("{{TRACKING}}") : "Template content mismatch";
    }
}
