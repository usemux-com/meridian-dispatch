package com.meridian.config;

import java.util.Locale;
import java.util.Objects;

public enum CarrierTier {
    ECONOMY(5, 18, 30_000, false, 10),
    STANDARD(3, 16, 25_000, false, 20),
    EXPRESS(1, 14, 15_000, false, 40),
    COLD_CHAIN_PRIORITY(1, 12, 12_000, true, 60);

    private final int maxTransitDays;
    private final int cutoffHourLocal;
    private final int maxParcelWeightGrams;
    private final boolean supportsColdChain;
    private final int priorityWeight;

    CarrierTier(
            int maxTransitDays,
            int cutoffHourLocal,
            int maxParcelWeightGrams,
            boolean supportsColdChain,
            int priorityWeight) {
        this.maxTransitDays = maxTransitDays;
        this.cutoffHourLocal = cutoffHourLocal;
        this.maxParcelWeightGrams = maxParcelWeightGrams;
        this.supportsColdChain = supportsColdChain;
        this.priorityWeight = priorityWeight;
    }

    public int maxTransitDays() {
        return maxTransitDays;
    }

    public int cutoffHourLocal() {
        return cutoffHourLocal;
    }

    public int maxParcelWeightGrams() {
        return maxParcelWeightGrams;
    }

    public boolean supportsColdChain() {
        return supportsColdChain;
    }

    public int priorityWeight() {
        return priorityWeight;
    }

    public boolean isFasterThan(CarrierTier other) {
        Objects.requireNonNull(other, "other");
        return this.maxTransitDays < other.maxTransitDays
                || (this.maxTransitDays == other.maxTransitDays
                        && this.priorityWeight > other.priorityWeight);
    }

    public static CarrierTier fromCode(String code) {
        Objects.requireNonNull(code, "code");
        String normalized = code.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return switch (normalized) {
            case "ECON", "ECONOMY" -> ECONOMY;
            case "STD", "STANDARD" -> STANDARD;
            case "EXP", "EXPRESS" -> EXPRESS;
            case "COLD", "COLD_CHAIN", "COLD_CHAIN_PRIORITY" -> COLD_CHAIN_PRIORITY;
            default -> throw new IllegalArgumentException("Unknown carrier tier code: " + code);
        };
    }
}
