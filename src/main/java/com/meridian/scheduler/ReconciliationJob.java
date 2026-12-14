package com.meridian.scheduler;

import com.meridian.auth.AuthContext;
import com.meridian.auth.TenantGuard;
import com.meridian.storage.ShipmentRecord;
import com.meridian.storage.ShipmentRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ReconciliationJob {
    public static final class ReconciliationReport {
        private final int matchedCount;
        private final int updatedCount;
        private final List<String> unmatchedTrackingNumbers;

        public ReconciliationReport(
                int matchedCount,
                int updatedCount,
                List<String> unmatchedTrackingNumbers) {
            this.matchedCount = matchedCount;
            this.updatedCount = updatedCount;
            this.unmatchedTrackingNumbers =
                    Collections.unmodifiableList(new ArrayList<>(unmatchedTrackingNumbers));
        }

        public int matchedCount() {
            return matchedCount;
        }

        public int updatedCount() {
            return updatedCount;
        }

        public List<String> unmatchedTrackingNumbers() {
            return unmatchedTrackingNumbers;
        }
    }

    private final ShipmentRepository repository;

    public ReconciliationJob(ShipmentRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    public ReconciliationReport reconcileCarrierScans(
            AuthContext systemCtx,
            Map<String, String> carrierStatusByTracking) {
        TenantGuard.requireSystemReconciler(systemCtx);
        Objects.requireNonNull(carrierStatusByTracking, "carrierStatusByTracking");

        int matched = 0;
        int updated = 0;
        List<String> unmatched = new ArrayList<>();

        for (Map.Entry<String, String> scan : carrierStatusByTracking.entrySet()) {
            String trackingNumber = scan.getKey();
            String carrierStatus = scan.getValue();
            Optional<ShipmentRecord> found = repository.findByTrackingGlobal(trackingNumber);
            if (found.isEmpty()) {
                unmatched.add(trackingNumber);
                continue;
            }
            matched++;
            ShipmentRecord existing = found.get();
            if (!existing.status().equals(carrierStatus)) {
                repository.save(existing.withStatus(carrierStatus));
                updated++;
            }
        }
        return new ReconciliationReport(matched, updated, unmatched);
    }
}
