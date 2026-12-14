package com.meridian.routing;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

public final class ArrivalTimeFormatter {
    public String formatArrival(Instant estimatedArrival, ZoneId zoneId) {
        Objects.requireNonNull(estimatedArrival, "estimatedArrival");
        Objects.requireNonNull(zoneId, "zoneId");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
        ZonedDateTime zoned = estimatedArrival.atZone(zoneId);
        return formatter.format(zoned);
    }

    public String formatArrivalUtc(Instant estimatedArrival) {
        Objects.requireNonNull(estimatedArrival, "estimatedArrival");
        return formatArrival(estimatedArrival, ZoneOffset.UTC);
    }

    public String formatWindowSummary(Instant earliest, Instant latest, ZoneId zoneId) {
        Objects.requireNonNull(earliest, "earliest");
        Objects.requireNonNull(latest, "latest");
        if (latest.isBefore(earliest)) {
            throw new IllegalArgumentException("latest arrival precedes earliest arrival");
        }
        return formatArrival(earliest, zoneId) + " .. " + formatArrival(latest, zoneId);
    }
}
