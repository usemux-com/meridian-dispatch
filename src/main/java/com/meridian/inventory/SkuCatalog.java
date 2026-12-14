package com.meridian.inventory;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class SkuCatalog {
    public static final class SkuSpec {
        private final String sku;
        private final String name;
        private final int unitWeightGrams;
        private final boolean coldChainRequired;
        private final int minTempCelsius;
        private final int maxTempCelsius;
        private final String handlingClass;

        public SkuSpec(
                String sku,
                String name,
                int unitWeightGrams,
                boolean coldChainRequired,
                int minTempCelsius,
                int maxTempCelsius,
                String handlingClass) {
            if (sku == null || sku.isBlank()) {
                throw new IllegalArgumentException("sku must not be blank");
            }
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            if (unitWeightGrams <= 0) {
                throw new IllegalArgumentException("unitWeightGrams must be positive");
            }
            if (minTempCelsius > maxTempCelsius) {
                throw new IllegalArgumentException("minTempCelsius exceeds maxTempCelsius");
            }
            this.sku = sku;
            this.name = name;
            this.unitWeightGrams = unitWeightGrams;
            this.coldChainRequired = coldChainRequired;
            this.minTempCelsius = minTempCelsius;
            this.maxTempCelsius = maxTempCelsius;
            this.handlingClass = Objects.requireNonNull(handlingClass, "handlingClass");
        }

        public String sku() {
            return sku;
        }

        public String name() {
            return name;
        }

        public int unitWeightGrams() {
            return unitWeightGrams;
        }

        public boolean coldChainRequired() {
            return coldChainRequired;
        }

        public int minTempCelsius() {
            return minTempCelsius;
        }

        public int maxTempCelsius() {
            return maxTempCelsius;
        }

        public String handlingClass() {
            return handlingClass;
        }
    }

    private final ConcurrentHashMap<String, SkuSpec> specsBySku = new ConcurrentHashMap<>();

    public void register(SkuSpec spec) {
        Objects.requireNonNull(spec, "spec");
        specsBySku.put(spec.sku(), spec);
    }

    public Optional<SkuSpec> find(String sku) {
        if (sku == null || sku.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(specsBySku.get(sku));
    }

    public SkuSpec require(String sku) {
        return find(sku).orElseThrow(() -> new IllegalArgumentException("Unknown SKU: " + sku));
    }

    public boolean requiresColdChain(String sku) {
        return require(sku).coldChainRequired();
    }

    public int totalWeightGrams(String sku, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        SkuSpec spec = require(sku);
        return Math.multiplyExact(spec.unitWeightGrams(), quantity);
    }

    public static SkuCatalog withDefaultCatalog() {
        SkuCatalog catalog = new SkuCatalog();
        catalog.register(new SkuSpec("SKU-BOX-100", "Standard Corrugated Kit", 450, false, 5, 40, "DRY"));
        catalog.register(new SkuSpec("SKU-OPT-204", "Optical Scanner Module", 820, false, 10, 35, "FRAGILE"));
        catalog.register(new SkuSpec("SKU-VAX-301", "Chilled Reagent Pack", 640, true, 2, 8, "COLD_2_8"));
        catalog.register(new SkuSpec("SKU-BIO-409", "Deep Freeze Sample Kit", 1100, true, -20, -10, "FROZEN"));
        catalog.register(new SkuSpec("SKU-LAB-512", "Calibration Sensor Crate", 1500, false, 0, 45, "STANDARD"));
        return catalog;
    }
}
