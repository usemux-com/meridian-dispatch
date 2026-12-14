package com.meridian.routing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ZoneMatrix {
    private Map<String, List<ZoneRule>> rulesByPair;
    private String version;
    private int totalRules;
    private Instant loadedAt;
    private boolean sealed;

    public ZoneMatrix(String version, List<ZoneRule> rules) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be blank");
        }
        Objects.requireNonNull(rules, "rules");
        this.version = version;
        this.rulesByPair = new HashMap<>();
        this.totalRules = 0;
        for (ZoneRule rule : rules) {
            registerRule(rule);
        }
        this.loadedAt = Instant.now();
        this.sealed = true;
    }

    private void registerRule(ZoneRule rule) {
        Objects.requireNonNull(rule, "rule");
        rulesByPair.computeIfAbsent(rule.pairKey(), k -> new ArrayList<>()).add(rule);
        totalRules++;
    }

    public List<ZoneRule> findRules(String originZone, String destinationZone) {
        if (originZone == null || destinationZone == null) {
            return List.of();
        }
        List<ZoneRule> matches = rulesByPair.get(originZone + "->" + destinationZone);
        if (matches == null || matches.isEmpty()) {
            return List.of();
        }
        return Collections.unmodifiableList(matches);
    }

    public boolean hasRoute(String originZone, String destinationZone) {
        return !findRules(originZone, destinationZone).isEmpty();
    }

    public String version() {
        return version;
    }

    public int totalRules() {
        return totalRules;
    }

    public Instant loadedAt() {
        return loadedAt;
    }

    public boolean isSealed() {
        return sealed;
    }
}
