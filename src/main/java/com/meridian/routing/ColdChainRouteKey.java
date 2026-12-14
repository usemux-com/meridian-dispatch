package com.meridian.routing;

import java.util.Objects;

public final class ColdChainRouteKey {
    private final RouteKey baseRoute;
    private final int minTempCelsius;

    public ColdChainRouteKey(RouteKey baseRoute, int minTempCelsius) {
        this.baseRoute = Objects.requireNonNull(baseRoute, "baseRoute");
        if (minTempCelsius < -80 || minTempCelsius > 25) {
            throw new IllegalArgumentException("minTempCelsius out of cold-chain range: " + minTempCelsius);
        }
        this.minTempCelsius = minTempCelsius;
    }

    public RouteKey baseRoute() {
        return baseRoute;
    }

    public int minTempCelsius() {
        return minTempCelsius;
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
    public int hashCode() {
        return Objects.hash(baseRoute, minTempCelsius);
    }

    @Override
    public String toString() {
        return baseRoute + "@min" + minTempCelsius + "C";
    }
}
