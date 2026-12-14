package com.meridian.routing;

import com.meridian.config.CarrierTier;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class ZoneMatrixLoader {
    private final Object loadLock = new Object();
    private final AtomicInteger loadCounter = new AtomicInteger(0);
    private volatile ZoneMatrix cachedMatrix;

    public ZoneMatrix getMatrix() {
        ZoneMatrix current = cachedMatrix;
        if (current != null) {
            return current;
        }
        synchronized (loadLock) {
            current = cachedMatrix;
            if (current == null) {
                current = buildDefaultMatrix(loadCounter.incrementAndGet());
                cachedMatrix = current;
            }
            return current;
        }
    }

    public void invalidate() {
        synchronized (loadLock) {
            cachedMatrix = null;
        }
    }

    public int loadCount() {
        return loadCounter.get();
    }

    private static ZoneMatrix buildDefaultMatrix(int revision) {
        List<ZoneRule> rules = List.of(
                new ZoneRule("ZR-01", "Z1", "Z2", "MERIDIAN-GROUND", CarrierTier.ECONOMY, 48, 320, false, 70, true),
                new ZoneRule("ZR-02", "Z1", "Z2", "ATLAS-PARCEL", CarrierTier.STANDARD, 24, 320, false, 85, true),
                new ZoneRule("ZR-03", "Z1", "Z2", "AERO-EXPRESS", CarrierTier.EXPRESS, 12, 320, false, 95, true),
                new ZoneRule("ZR-04", "Z1", "Z2", "CRYO-LINE", CarrierTier.COLD_CHAIN_PRIORITY, 10, 320, true, 98, true),
                new ZoneRule("ZR-05", "Z1", "Z3", "MERIDIAN-GROUND", CarrierTier.ECONOMY, 72, 950, false, 65, true),
                new ZoneRule("ZR-06", "Z1", "Z3", "ATLAS-PARCEL", CarrierTier.STANDARD, 36, 950, false, 82, true),
                new ZoneRule("ZR-07", "Z1", "Z3", "AERO-EXPRESS", CarrierTier.EXPRESS, 16, 950, false, 94, true),
                new ZoneRule("ZR-08", "Z1", "Z3", "CRYO-LINE", CarrierTier.COLD_CHAIN_PRIORITY, 14, 950, true, 99, true),
                new ZoneRule("ZR-09", "Z2", "Z4", "ATLAS-PARCEL", CarrierTier.STANDARD, 40, 1180, false, 80, true),
                new ZoneRule("ZR-10", "Z2", "Z4", "CRYO-LINE", CarrierTier.COLD_CHAIN_PRIORITY, 18, 1180, true, 96, true),
                new ZoneRule("ZR-11", "Z3", "Z1", "AERO-EXPRESS", CarrierTier.EXPRESS, 16, 950, false, 92, true),
                new ZoneRule("ZR-12", "Z3", "Z1", "LEGACY-FREIGHT", CarrierTier.STANDARD, 60, 950, false, 40, false));
        return new ZoneMatrix("matrix-v" + revision, rules);
    }
}
