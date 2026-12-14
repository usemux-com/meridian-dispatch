package com.meridian.scheduler;

import com.meridian.auth.AuthContext;
import com.meridian.metrics.AuditLogEncoder;
import com.meridian.metrics.DispatchMetrics;
import com.meridian.routing.ArrivalTimeFormatter;
import com.meridian.routing.ManifestLabelFormatter;
import com.meridian.storage.ShipmentRecord;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class DispatchWorkerPool implements AutoCloseable {
    public static final class FormattedManifest {
        private final String trackingNumber;
        private final String manifestLine;
        private final String arrivalWindow;
        private final String auditEntry;

        public FormattedManifest(
                String trackingNumber,
                String manifestLine,
                String arrivalWindow,
                String auditEntry) {
            this.trackingNumber = trackingNumber;
            this.manifestLine = manifestLine;
            this.arrivalWindow = arrivalWindow;
            this.auditEntry = auditEntry;
        }

        public String trackingNumber() {
            return trackingNumber;
        }

        public String manifestLine() {
            return manifestLine;
        }

        public String arrivalWindow() {
            return arrivalWindow;
        }

        public String auditEntry() {
            return auditEntry;
        }
    }

    private final ManifestLabelFormatter manifestFormatter;
    private final ArrivalTimeFormatter arrivalFormatter;
    private final AuditLogEncoder auditLogEncoder;
    private final DispatchMetrics metrics;
    private final ExecutorService workers;

    public DispatchWorkerPool(
            int workerCount,
            ManifestLabelFormatter manifestFormatter,
            ArrivalTimeFormatter arrivalFormatter,
            AuditLogEncoder auditLogEncoder,
            DispatchMetrics metrics) {
        if (workerCount < 1 || workerCount > 64) {
            throw new IllegalArgumentException("workerCount out of bounds: " + workerCount);
        }
        this.manifestFormatter = Objects.requireNonNull(manifestFormatter, "manifestFormatter");
        this.arrivalFormatter = Objects.requireNonNull(arrivalFormatter, "arrivalFormatter");
        this.auditLogEncoder = Objects.requireNonNull(auditLogEncoder, "auditLogEncoder");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
        this.workers = Executors.newFixedThreadPool(workerCount);
    }

    public List<FormattedManifest> renderBatch(
            AuthContext ctx,
            List<ShipmentRecord> records,
            ZoneId destinationZone)
            throws InterruptedException {
        Objects.requireNonNull(ctx, "ctx");
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(destinationZone, "destinationZone");

        List<Callable<FormattedManifest>> tasks = new ArrayList<>(records.size());
        for (ShipmentRecord record : records) {
            tasks.add(() -> formatSingle(ctx, record, destinationZone));
        }

        List<Future<FormattedManifest>> futures = workers.invokeAll(tasks);
        List<FormattedManifest> outputs = new ArrayList<>(futures.size());
        for (Future<FormattedManifest> future : futures) {
            try {
                outputs.add(future.get());
            } catch (ExecutionException ex) {
                throw new IllegalStateException("Manifest formatting task failed", ex.getCause());
            }
        }
        return Collections.unmodifiableList(outputs);
    }

    private FormattedManifest formatSingle(
            AuthContext ctx,
            ShipmentRecord record,
            ZoneId destinationZone) {
        Date dispatchDate = Date.from(record.createdAt());
        String manifestLine = manifestFormatter.formatManifestLine(record, dispatchDate);
        Instant earliest = record.createdAt().plusSeconds(record.tier().maxTransitDays() * 43_200L);
        Instant latest = record.createdAt().plusSeconds(record.tier().maxTransitDays() * 86_400L);
        String arrivalWindow = arrivalFormatter.formatWindowSummary(earliest, latest, destinationZone);
        String auditEntry = auditLogEncoder.encodeDispatchEvent(
                ctx, "MANIFEST_RENDERED", record.trackingNumber(), record.carrierCode());
        metrics.recordAuditEncoded();
        return new FormattedManifest(record.trackingNumber(), manifestLine, arrivalWindow, auditEntry);
    }

    @Override
    public void close() {
        workers.shutdownNow();
    }
}
