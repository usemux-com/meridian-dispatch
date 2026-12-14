package com.meridian.routing;

import java.util.Objects;

public final class ColdChainRouteKey {
    private final RouteKey baseRoute;
    private final int minTempCelsius;
    private final String packagingSpec;

    public ColdChainRouteKey(RouteKey baseRoute, int minTempCelsius) {
        this(baseRoute, minTempCelsius, "STANDARD_GEL");
    }

    public ColdChainRouteKey(RouteKey baseRoute, int minTempCelsius, String packagingSpec) {
        this.baseRoute = Objects.requireNonNull(baseRoute, "baseRoute");
        if (minTempCelsius < -80 || minTempCelsius > 25) {
            throw new IllegalArgumentException("minTempCelsius out of cold-chain range: " + minTempCelsius);
        }
        if (packagingSpec == null || packagingSpec.isBlank()) {
            throw new IllegalArgumentException("packagingSpec must not be blank");
        }
        this.minTempCelsius = minTempCelsius;
        this.packagingSpec = packagingSpec;
    }

    public RouteKey baseRoute() {
        return baseRoute;
    }

    public int minTempCelsius() {
        return minTempCelsius;
    }

    public String packagingSpec() {
        return packagingSpec;
    }

    public String tenantId() {
        return baseRoute.tenantId();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ColdChainRouteKey other)) {
            return false;
        }
        return minTempCelsius == other.minTempCelsius && baseRoute.equals(other.baseRoute);
    }

    @Override
    public String toString() {
        return baseRoute + "@min" + minTempCelsius + "C[" + packagingSpec + "]";
    }
}
