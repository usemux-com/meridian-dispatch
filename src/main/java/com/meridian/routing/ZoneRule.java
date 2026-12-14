package com.meridian.routing;

import com.meridian.config.CarrierTier;
import java.util.Objects;

public final class ZoneRule {
    private final String ruleId;
    private final String originZone;
    private final String destinationZone;
    private final String carrierCode;
    private final CarrierTier tier;
    private final int transitHours;
    private final int distanceKm;
    private final boolean coldChainCapable;
    private final int priorityScore;
    private final boolean active;

    public ZoneRule(
            String ruleId,
            String originZone,
            String destinationZone,
            String carrierCode,
            CarrierTier tier,
            int transitHours,
            int distanceKm,
            boolean coldChainCapable,
            int priorityScore,
            boolean active) {
        if (ruleId == null || ruleId.isBlank()) {
            throw new IllegalArgumentException("ruleId must not be blank");
        }
        if (originZone == null || originZone.isBlank()) {
            throw new IllegalArgumentException("originZone must not be blank");
        }
        if (destinationZone == null || destinationZone.isBlank()) {
            throw new IllegalArgumentException("destinationZone must not be blank");
        }
        if (carrierCode == null || carrierCode.isBlank()) {
            throw new IllegalArgumentException("carrierCode must not be blank");
        }
        if (transitHours <= 0 || distanceKm < 0) {
            throw new IllegalArgumentException("Invalid transitHours or distanceKm");
        }
        this.ruleId = ruleId;
        this.originZone = originZone;
        this.destinationZone = destinationZone;
        this.carrierCode = carrierCode;
        this.tier = Objects.requireNonNull(tier, "tier");
        this.transitHours = transitHours;
        this.distanceKm = distanceKm;
        this.coldChainCapable = coldChainCapable;
        this.priorityScore = priorityScore;
        this.active = active;
    }

    public String ruleId() {
        return ruleId;
    }

    public String originZone() {
        return originZone;
    }

    public String destinationZone() {
        return destinationZone;
    }

    public String carrierCode() {
        return carrierCode;
    }

    public CarrierTier tier() {
        return tier;
    }

    public int transitHours() {
        return transitHours;
    }

    public int distanceKm() {
        return distanceKm;
    }

    public boolean coldChainCapable() {
        return coldChainCapable;
    }

    public int priorityScore() {
        return priorityScore;
    }

    public boolean active() {
        return active;
    }

    public String pairKey() {
        return originZone + "->" + destinationZone;
    }

    public boolean isEligibleFor(CarrierTier requestedTier, boolean needsColdChain) {
        Objects.requireNonNull(requestedTier, "requestedTier");
        if (!active) {
            return false;
        }
        if (needsColdChain && !coldChainCapable) {
            return false;
        }
        return this.tier == requestedTier;
    }
}
