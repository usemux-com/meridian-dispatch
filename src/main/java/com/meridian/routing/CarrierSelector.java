package com.meridian.routing;

import com.meridian.cache.RoutePlanCache;
import com.meridian.cache.RoutePlanCache.RoutePlan;
import com.meridian.config.CarrierTier;
import com.meridian.config.DispatchConfig;
import com.meridian.config.TenantLimits;
import com.meridian.inventory.SkuCatalog;
import com.meridian.inventory.SkuCatalog.SkuSpec;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class CarrierSelector {
    private final ZoneMatrixLoader matrixLoader;
    private final RoutePlanCache routePlanCache;
    private final SkuCatalog skuCatalog;
    private final DispatchConfig config;

    public CarrierSelector(
            ZoneMatrixLoader matrixLoader,
            RoutePlanCache routePlanCache,
            SkuCatalog skuCatalog,
            DispatchConfig config) {
        this.matrixLoader = Objects.requireNonNull(matrixLoader, "matrixLoader");
        this.routePlanCache = Objects.requireNonNull(routePlanCache, "routePlanCache");
        this.skuCatalog = Objects.requireNonNull(skuCatalog, "skuCatalog");
        this.config = Objects.requireNonNull(config, "config");
    }

    public RoutePlan selectPlan(
            String tenantId,
            String originZone,
            String destinationZone,
            String sku,
            int quantity,
            CarrierTier requestedTier) {
        Objects.requireNonNull(requestedTier, "requestedTier");
        TenantLimits limits = config.limitsFor(tenantId);
        if (!limits.allowsTier(requestedTier)) {
            throw new IllegalArgumentException(
                    "Tenant " + tenantId + " is not entitled to carrier tier " + requestedTier);
        }
        SkuSpec spec = skuCatalog.require(sku);
        int weightGrams = skuCatalog.totalWeightGrams(sku, quantity);
        if (weightGrams > requestedTier.maxParcelWeightGrams()) {
            throw new IllegalArgumentException(
                    "Parcel weight " + weightGrams + "g exceeds limit for " + requestedTier);
        }
        if (spec.coldChainRequired() && !requestedTier.supportsColdChain()) {
            throw new IllegalArgumentException(
                    "Cold-chain SKU " + sku + " requires a cold-chain carrier tier");
        }

        RouteKey baseKey = new RouteKey(tenantId, originZone, destinationZone, requestedTier);
        if (spec.coldChainRequired()) {
            ColdChainRouteKey coldKey = new ColdChainRouteKey(baseKey, spec.minTempCelsius());
            Optional<RoutePlan> cached = routePlanCache.getColdChain(coldKey);
            if (cached.isPresent()) {
                return cached.get();
            }
            RoutePlan computed = computeFromMatrix(originZone, destinationZone, requestedTier, true);
            routePlanCache.putColdChain(coldKey, computed);
            return computed;
        }

        Optional<RoutePlan> cached = routePlanCache.getStandard(baseKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        RoutePlan computed = computeFromMatrix(originZone, destinationZone, requestedTier, false);
        routePlanCache.putStandard(baseKey, computed);
        return computed;
    }

    private RoutePlan computeFromMatrix(
            String originZone,
            String destinationZone,
            CarrierTier requestedTier,
            boolean needsColdChain) {
        ZoneMatrix matrix = matrixLoader.getMatrix();
        List<ZoneRule> candidates = matrix.findRules(originZone, destinationZone);
        ZoneRule selected = candidates.stream()
                .filter(rule -> rule.isEligibleFor(requestedTier, needsColdChain))
                .max(Comparator.comparingInt(ZoneRule::priorityScore)
                        .thenComparing(Comparator.comparingInt(ZoneRule::transitHours).reversed()))
                .orElseThrow(() -> new IllegalStateException(
                        "No active carrier rule for "
                                + originZone
                                + "->"
                                + destinationZone
                                + " tier="
                                + requestedTier));
        return new RoutePlan(
                selected.carrierCode(),
                selected.tier(),
                selected.transitHours(),
                selected.coldChainCapable(),
                matrix.version(),
                Instant.now());
    }
}
