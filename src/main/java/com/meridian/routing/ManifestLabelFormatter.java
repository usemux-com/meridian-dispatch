package com.meridian.routing;

import com.meridian.storage.ShipmentRecord;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

public final class ManifestLabelFormatter {
    private static final String ISO_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'";
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final SimpleDateFormat ISO_FMT = createUtcFormat();

    private static SimpleDateFormat createUtcFormat() {
        SimpleDateFormat formatter = new SimpleDateFormat(ISO_PATTERN, Locale.ROOT);
        formatter.setTimeZone(UTC);
        return formatter;
    }

    public String formatDispatchDate(Date dispatchDate) {
        Objects.requireNonNull(dispatchDate, "dispatchDate");
        return ISO_FMT.format(dispatchDate);
    }

    public String formatManifestLine(ShipmentRecord record, Date dispatchDate) {
        Objects.requireNonNull(record, "record");
        String ts = formatDispatchDate(dispatchDate);
        return "MANIFEST|"
                + record.tenantId()
                + "|"
                + record.trackingNumber()
                + "|"
                + record.originZone()
                + "->"
                + record.destinationZone()
                + "|"
                + record.carrierCode()
                + "|"
                + record.tier().name()
                + "|QTY="
                + record.quantity()
                + "|TS="
                + ts;
    }
}
