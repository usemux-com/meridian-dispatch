package com.meridian.routing;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public final class ArrivalTimeFormatter {
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    public String formatArrival(Instant estimatedArrival, ZoneId zoneId) {
        Objects.requireNonNull(estimatedArrival, "estimatedArrival");
        Objects.requireNonNull(zoneId, "zoneId");
        ZonedDateTime zoned = estimatedArrival.truncatedTo(ChronoUnit.SECONDS).atZone(zoneId);
        return ISO_FORMATTER.format(zoned);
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
