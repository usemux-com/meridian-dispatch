package com.meridian.scheduler;

import com.meridian.config.CarrierTier;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class SlaDeadlineCalculator {
    public enum BreachSeverity {
        ON_TRACK,
        WATCH,
        AT_RISK,
        BREACHED,
        CRITICAL_BREACH
    }

    public static final class RegionProfile {
        private final String regionCode;
        private final ZoneId zoneId;
        private final int openHourLocal;
        private final int closeHourLocal;
        private final boolean saturdayDispatchEnabled;
        private final int customsClearanceBufferHours;
        private final int coldChainMaxHoldHours;

        public RegionProfile(
                String regionCode,
                ZoneId zoneId,
                int openHourLocal,
                int closeHourLocal,
                boolean saturdayDispatchEnabled,
                int customsClearanceBufferHours,
                int coldChainMaxHoldHours) {
            this.regionCode = Objects.requireNonNull(regionCode, "regionCode");
            this.zoneId = Objects.requireNonNull(zoneId, "zoneId");
            this.openHourLocal = openHourLocal;
            this.closeHourLocal = closeHourLocal;
            this.saturdayDispatchEnabled = saturdayDispatchEnabled;
            this.customsClearanceBufferHours = customsClearanceBufferHours;
            this.coldChainMaxHoldHours = coldChainMaxHoldHours;
        }

        public String regionCode() {
            return regionCode;
        }

        public ZoneId zoneId() {
            return zoneId;
        }

        public int openHourLocal() {
            return openHourLocal;
        }

        public int closeHourLocal() {
            return closeHourLocal;
        }

        public boolean saturdayDispatchEnabled() {
            return saturdayDispatchEnabled;
        }

        public int customsClearanceBufferHours() {
            return customsClearanceBufferHours;
        }

        public int coldChainMaxHoldHours() {
            return coldChainMaxHoldHours;
        }
    }

    public static final class PeakWindow {
        private final String label;
        private final MonthDay startInclusive;
        private final MonthDay endInclusive;
        private final int extraTransitHours;
        private final int cutoffShiftHours;

        public PeakWindow(
                String label,
                MonthDay startInclusive,
                MonthDay endInclusive,
                int extraTransitHours,
                int cutoffShiftHours) {
            this.label = Objects.requireNonNull(label, "label");
            this.startInclusive = Objects.requireNonNull(startInclusive, "startInclusive");
            this.endInclusive = Objects.requireNonNull(endInclusive, "endInclusive");
            this.extraTransitHours = extraTransitHours;
            this.cutoffShiftHours = cutoffShiftHours;
        }

        public String label() {
            return label;
        }

        public int extraTransitHours() {
            return extraTransitHours;
        }

        public int cutoffShiftHours() {
            return cutoffShiftHours;
        }

        public boolean contains(LocalDate date) {
            MonthDay md = MonthDay.from(date);
            if (!startInclusive.isAfter(endInclusive)) {
                return !md.isBefore(startInclusive) && !md.isAfter(endInclusive);
            }
            return !md.isBefore(startInclusive) || !md.isAfter(endInclusive);
        }
    }

    public static final class DeadlineAssessment {
        private final Instant dispatchCutoffUtc;
        private final Instant commitDeadlineUtc;
        private final int effectiveTransitHours;
        private final int peakBufferHours;
        private final boolean holidayShifted;
        private final String appliedPeakWindow;

        public DeadlineAssessment(
                Instant dispatchCutoffUtc,
                Instant commitDeadlineUtc,
                int effectiveTransitHours,
                int peakBufferHours,
                boolean holidayShifted,
                String appliedPeakWindow) {
            this.dispatchCutoffUtc = Objects.requireNonNull(dispatchCutoffUtc, "dispatchCutoffUtc");
            this.commitDeadlineUtc = Objects.requireNonNull(commitDeadlineUtc, "commitDeadlineUtc");
            this.effectiveTransitHours = effectiveTransitHours;
            this.peakBufferHours = peakBufferHours;
            this.holidayShifted = holidayShifted;
            this.appliedPeakWindow = appliedPeakWindow;
        }

        public Instant dispatchCutoffUtc() {
            return dispatchCutoffUtc;
        }

        public Instant commitDeadlineUtc() {
            return commitDeadlineUtc;
        }

        public int effectiveTransitHours() {
            return effectiveTransitHours;
        }

        public int peakBufferHours() {
            return peakBufferHours;
        }

        public boolean holidayShifted() {
            return holidayShifted;
        }

        public String appliedPeakWindow() {
            return appliedPeakWindow;
        }
    }

    private static final int DEFAULT_BASE_TRANSIT_HOURS = 36;
    private static final int MAX_HOLIDAY_LOOKAHEAD_DAYS = 14;
    private static final int DEFAULT_RETENTION_DAYS = 30;
    private static final int MAX_RETENTION_DAYS = 3650;

    private final Map<String, RegionProfile> regionProfiles;
    private final Map<String, Set<LocalDate>> holidaysByRegion;
    private final Map<String, Integer> baseZoneTransitHours;
    private final Map<CarrierTier, Double> tierSpeedFactor;
    private final Map<CarrierTier, Integer> tierGraceMinutes;
    private final List<PeakWindow> peakWindows;

    public SlaDeadlineCalculator() {
        this.regionProfiles = Collections.unmodifiableMap(buildDefaultRegions());
        this.holidaysByRegion = Collections.unmodifiableMap(buildDefaultHolidays());
        this.baseZoneTransitHours = Collections.unmodifiableMap(buildDefaultZoneTransitTable());
        this.tierSpeedFactor = Collections.unmodifiableMap(buildTierSpeedFactors());
        this.tierGraceMinutes = Collections.unmodifiableMap(buildTierGraceMinutes());
        this.peakWindows = List.of(
                new PeakWindow("SPRING_RESTOCK", MonthDay.of(3, 25), MonthDay.of(4, 10), 4, 1),
                new PeakWindow("MIDYEAR_PROMO", MonthDay.of(7, 8), MonthDay.of(7, 22), 6, 1),
                new PeakWindow("AUTUMN_HARVEST", MonthDay.of(10, 10), MonthDay.of(10, 24), 4, 0),
                new PeakWindow("Q4_PEAK_SURGE", MonthDay.of(11, 20), MonthDay.of(12, 28), 12, 2),
                new PeakWindow("YEAR_END_CLOSE", MonthDay.of(12, 29), MonthDay.of(1, 4), 8, 2));
    }

    private static Map<String, RegionProfile> buildDefaultRegions() {
        Map<String, RegionProfile> map = new HashMap<>();
        map.put("US-EAST", new RegionProfile("US-EAST", ZoneId.of("America/New_York"), 7, 19, true, 0, 48));
        map.put("US-CENTRAL", new RegionProfile("US-CENTRAL", ZoneId.of("America/Chicago"), 7, 19, true, 0, 48));
        map.put("US-WEST", new RegionProfile("US-WEST", ZoneId.of("America/Los_Angeles"), 7, 19, true, 0, 48));
        map.put("CA-TOR", new RegionProfile("CA-TOR", ZoneId.of("America/Toronto"), 8, 18, false, 4, 42));
        map.put("UK-LON", new RegionProfile("UK-LON", ZoneId.of("Europe/London"), 8, 18, true, 4, 42));
        map.put("EU-WEST", new RegionProfile("EU-WEST", ZoneId.of("Europe/Paris"), 8, 18, false, 6, 40));
        map.put("EU-CENTRAL", new RegionProfile("EU-CENTRAL", ZoneId.of("Europe/Berlin"), 7, 18, false, 6, 40));
        map.put("APAC-SG", new RegionProfile("APAC-SG", ZoneId.of("Asia/Singapore"), 8, 20, true, 6, 36));
        map.put("APAC-TYO", new RegionProfile("APAC-TYO", ZoneId.of("Asia/Tokyo"), 8, 19, true, 6, 36));
        map.put("LATAM-SP", new RegionProfile("LATAM-SP", ZoneId.of("America/Sao_Paulo"), 8, 18, false, 10, 36));
        return map;
    }

    private static Map<String, Set<LocalDate>> buildDefaultHolidays() {
        Map<String, Set<LocalDate>> map = new HashMap<>();
        Set<LocalDate> usHolidays = new HashSet<>();
        addUsHolidaysForYear(usHolidays, 2025);
        addUsHolidaysForYear(usHolidays, 2026);
        addUsHolidaysForYear(usHolidays, 2027);
        map.put("US-EAST", Collections.unmodifiableSet(usHolidays));
        map.put("US-CENTRAL", Collections.unmodifiableSet(usHolidays));
        map.put("US-WEST", Collections.unmodifiableSet(usHolidays));

        Set<LocalDate> caHolidays = new HashSet<>();
        addCanadaHolidaysForYear(caHolidays, 2025);
        addCanadaHolidaysForYear(caHolidays, 2026);
        addCanadaHolidaysForYear(caHolidays, 2027);
        map.put("CA-TOR", Collections.unmodifiableSet(caHolidays));

        Set<LocalDate> euHolidays = new HashSet<>();
        addEuHolidaysForYear(euHolidays, 2025);
        addEuHolidaysForYear(euHolidays, 2026);
        addEuHolidaysForYear(euHolidays, 2027);
        map.put("UK-LON", Collections.unmodifiableSet(euHolidays));
        map.put("EU-WEST", Collections.unmodifiableSet(euHolidays));
        map.put("EU-CENTRAL", Collections.unmodifiableSet(euHolidays));

        Set<LocalDate> apacHolidays = new HashSet<>();
        addApacHolidaysForYear(apacHolidays, 2025);
        addApacHolidaysForYear(apacHolidays, 2026);
        addApacHolidaysForYear(apacHolidays, 2027);
        map.put("APAC-SG", Collections.unmodifiableSet(apacHolidays));
        map.put("APAC-TYO", Collections.unmodifiableSet(apacHolidays));

        Set<LocalDate> latamHolidays = new HashSet<>();
        addLatamHolidaysForYear(latamHolidays, 2025);
        addLatamHolidaysForYear(latamHolidays, 2026);
        addLatamHolidaysForYear(latamHolidays, 2027);
        map.put("LATAM-SP", Collections.unmodifiableSet(latamHolidays));
        return map;
    }

    private static void addUsHolidaysForYear(Set<LocalDate> target, int year) {
        target.add(LocalDate.of(year, 1, 1));
        target.add(nthDayOfWeek(year, 1, DayOfWeek.MONDAY, 3));
        target.add(nthDayOfWeek(year, 2, DayOfWeek.MONDAY, 3));
        target.add(lastDayOfWeek(year, 5, DayOfWeek.MONDAY));
        target.add(LocalDate.of(year, 6, 19));
        target.add(LocalDate.of(year, 7, 4));
        target.add(nthDayOfWeek(year, 9, DayOfWeek.MONDAY, 1));
        target.add(LocalDate.of(year, 11, 11));
        target.add(nthDayOfWeek(year, 11, DayOfWeek.THURSDAY, 4));
        target.add(LocalDate.of(year, 12, 25));
    }

    private static void addCanadaHolidaysForYear(Set<LocalDate> target, int year) {
        target.add(LocalDate.of(year, 1, 1));
        target.add(nthDayOfWeek(year, 2, DayOfWeek.MONDAY, 3));
        target.add(LocalDate.of(year, 7, 1));
        target.add(nthDayOfWeek(year, 8, DayOfWeek.MONDAY, 1));
        target.add(nthDayOfWeek(year, 9, DayOfWeek.MONDAY, 1));
        target.add(nthDayOfWeek(year, 10, DayOfWeek.MONDAY, 2));
        target.add(LocalDate.of(year, 11, 11));
        target.add(LocalDate.of(year, 12, 25));
        target.add(LocalDate.of(year, 12, 26));
    }

    private static void addEuHolidaysForYear(Set<LocalDate> target, int year) {
        target.add(LocalDate.of(year, 1, 1));
        target.add(LocalDate.of(year, 5, 1));
        target.add(LocalDate.of(year, 5, 8));
        target.add(LocalDate.of(year, 8, 15));
        target.add(LocalDate.of(year, 11, 1));
        target.add(LocalDate.of(year, 12, 25));
        target.add(LocalDate.of(year, 12, 26));
    }

    private static void addApacHolidaysForYear(Set<LocalDate> target, int year) {
        target.add(LocalDate.of(year, 1, 1));
        target.add(LocalDate.of(year, 5, 1));
        target.add(LocalDate.of(year, 8, 9));
        target.add(LocalDate.of(year, 12, 25));
    }

    private static void addLatamHolidaysForYear(Set<LocalDate> target, int year) {
        target.add(LocalDate.of(year, 1, 1));
        target.add(LocalDate.of(year, 4, 21));
        target.add(LocalDate.of(year, 5, 1));
        target.add(LocalDate.of(year, 9, 7));
        target.add(LocalDate.of(year, 10, 12));
        target.add(LocalDate.of(year, 11, 2));
        target.add(LocalDate.of(year, 11, 15));
        target.add(LocalDate.of(year, 12, 25));
    }

    private static LocalDate nthDayOfWeek(int year, int month, DayOfWeek dow, int ordinal) {
        LocalDate date = LocalDate.of(year, month, 1);
        int delta = (dow.getValue() - date.getDayOfWeek().getValue() + 7) % 7;
        return date.plusDays(delta + 7L * (ordinal - 1));
    }

    private static LocalDate lastDayOfWeek(int year, int month, DayOfWeek dow) {
        LocalDate end = LocalDate.of(year, month, 1).plusMonths(1).minusDays(1);
        int delta = (end.getDayOfWeek().getValue() - dow.getValue() + 7) % 7;
        return end.minusDays(delta);
    }

    private static Map<String, Integer> buildDefaultZoneTransitTable() {
        Map<String, Integer> table = new HashMap<>();
        registerSymmetric(table, "Z1", "Z1", 12);
        registerSymmetric(table, "Z1", "Z2", 24);
        registerSymmetric(table, "Z1", "Z3", 36);
        registerSymmetric(table, "Z1", "Z4", 48);
        registerSymmetric(table, "Z1", "Z5", 60);
        registerSymmetric(table, "Z1", "Z6", 72);
        registerSymmetric(table, "Z1", "Z7", 84);
        registerSymmetric(table, "Z1", "Z8", 96);

        registerSymmetric(table, "Z2", "Z2", 12);
        registerSymmetric(table, "Z2", "Z3", 24);
        registerSymmetric(table, "Z2", "Z4", 36);
        registerSymmetric(table, "Z2", "Z5", 48);
        registerSymmetric(table, "Z2", "Z6", 60);
        registerSymmetric(table, "Z2", "Z7", 72);
        registerSymmetric(table, "Z2", "Z8", 84);

        registerSymmetric(table, "Z3", "Z3", 12);
        registerSymmetric(table, "Z3", "Z4", 24);
        registerSymmetric(table, "Z3", "Z5", 36);
        registerSymmetric(table, "Z3", "Z6", 48);
        registerSymmetric(table, "Z3", "Z7", 60);
        registerSymmetric(table, "Z3", "Z8", 72);

        registerSymmetric(table, "Z4", "Z4", 12);
        registerSymmetric(table, "Z4", "Z5", 24);
        registerSymmetric(table, "Z4", "Z6", 36);
        registerSymmetric(table, "Z4", "Z7", 48);
        registerSymmetric(table, "Z4", "Z8", 60);

        registerSymmetric(table, "Z5", "Z5", 16);
        registerSymmetric(table, "Z5", "Z6", 28);
        registerSymmetric(table, "Z5", "Z7", 40);
        registerSymmetric(table, "Z5", "Z8", 52);

        registerSymmetric(table, "Z6", "Z6", 16);
        registerSymmetric(table, "Z6", "Z7", 28);
        registerSymmetric(table, "Z6", "Z8", 40);

        registerSymmetric(table, "Z7", "Z7", 18);
        registerSymmetric(table, "Z7", "Z8", 30);
        registerSymmetric(table, "Z8", "Z8", 18);
        return table;
    }

    private static void registerSymmetric(
            Map<String, Integer> table,
            String zoneA,
            String zoneB,
            int hours) {
        table.put(zoneA + "->" + zoneB, hours);
        table.put(zoneB + "->" + zoneA, hours);
    }

    private static Map<CarrierTier, Double> buildTierSpeedFactors() {
        Map<CarrierTier, Double> factors = new EnumMap<>(CarrierTier.class);
        factors.put(CarrierTier.ECONOMY, 1.45);
        factors.put(CarrierTier.STANDARD, 1.00);
        factors.put(CarrierTier.EXPRESS, 0.55);
        factors.put(CarrierTier.COLD_CHAIN_PRIORITY, 0.45);
        return factors;
    }

    private static Map<CarrierTier, Integer> buildTierGraceMinutes() {
        Map<CarrierTier, Integer> grace = new EnumMap<>(CarrierTier.class);
        grace.put(CarrierTier.ECONOMY, 240);
        grace.put(CarrierTier.STANDARD, 120);
        grace.put(CarrierTier.EXPRESS, 45);
        grace.put(CarrierTier.COLD_CHAIN_PRIORITY, 15);
        return grace;
    }

    public RegionProfile profileForRegion(String regionCode) {
        Objects.requireNonNull(regionCode, "regionCode");
        RegionProfile profile = regionProfiles.get(regionCode);
        if (profile == null) {
            throw new IllegalArgumentException("Unknown warehouse region: " + regionCode);
        }
        return profile;
    }

    public boolean isHoliday(String regionCode, LocalDate date) {
        Objects.requireNonNull(regionCode, "regionCode");
        Objects.requireNonNull(date, "date");
        Set<LocalDate> regionHolidays = holidaysByRegion.get(regionCode);
        return regionHolidays != null && regionHolidays.contains(date);
    }

    public boolean isOperatingDay(RegionProfile profile, LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        if (dow == DayOfWeek.SUNDAY) {
            return false;
        }
        if (dow == DayOfWeek.SATURDAY && !profile.saturdayDispatchEnabled()) {
            return false;
        }
        return !isHoliday(profile.regionCode(), date);
    }

    public LocalDate nextOperatingDay(RegionProfile profile, LocalDate startDate) {
        LocalDate cursor = startDate;
        for (int i = 0; i < MAX_HOLIDAY_LOOKAHEAD_DAYS; i++) {
            if (isOperatingDay(profile, cursor)) {
                return cursor;
            }
            cursor = cursor.plusDays(1);
        }
        throw new IllegalStateException(
                "No operating day found within lookahead window for region " + profile.regionCode());
    }

    public PeakWindow activePeakWindow(LocalDate date) {
        Objects.requireNonNull(date, "date");
        for (PeakWindow window : peakWindows) {
            if (window.contains(date)) {
                return window;
            }
        }
        return null;
    }

    public int baseTransitHoursForZones(String originZone, String destinationZone) {
        Objects.requireNonNull(originZone, "originZone");
        Objects.requireNonNull(destinationZone, "destinationZone");
        return baseZoneTransitHours.getOrDefault(
                originZone + "->" + destinationZone, DEFAULT_BASE_TRANSIT_HOURS);
    }

    public int computeEffectiveTransitHours(
            String regionCode,
            String originZone,
            String destinationZone,
            CarrierTier tier,
            boolean internationalCrossBorder,
            LocalDate dispatchDate) {
        RegionProfile profile = profileForRegion(regionCode);
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(dispatchDate, "dispatchDate");

        int baseHours = baseTransitHoursForZones(originZone, destinationZone);
        double factor = tierSpeedFactor.getOrDefault(tier, 1.0);
        int scaledHours = Math.max(6, (int) Math.ceil(baseHours * factor));
        int customsHours = internationalCrossBorder ? profile.customsClearanceBufferHours() : 0;

        PeakWindow peak = activePeakWindow(dispatchDate);
        int peakHours = peak == null ? 0 : peak.extraTransitHours();
        if (tier == CarrierTier.COLD_CHAIN_PRIORITY && peakHours > 0) {
            peakHours = Math.min(peakHours, 4);
        }

        int totalHours = scaledHours + customsHours + peakHours;
        if (tier == CarrierTier.COLD_CHAIN_PRIORITY) {
            totalHours = Math.min(totalHours, profile.coldChainMaxHoldHours());
        }
        return totalHours;
    }

    public DeadlineAssessment assessDispatchSla(
            String regionCode,
            String originZone,
            String destinationZone,
            CarrierTier tier,
            boolean internationalCrossBorder,
            Instant orderReceivedUtc) {
        RegionProfile profile = profileForRegion(regionCode);
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(orderReceivedUtc, "orderReceivedUtc");

        ZonedDateTime receivedLocal = orderReceivedUtc.atZone(profile.zoneId());
        LocalDate initialDate = receivedLocal.toLocalDate();
        PeakWindow peak = activePeakWindow(initialDate);
        int cutoffShift = peak == null ? 0 : peak.cutoffShiftHours();
        int effectiveCutoffHour = Math.max(profile.openHourLocal() + 1, tier.cutoffHourLocal() - cutoffShift);

        LocalDate dispatchDate = initialDate;
        boolean holidayShifted = false;
        if (!isOperatingDay(profile, dispatchDate)) {
            dispatchDate = nextOperatingDay(profile, dispatchDate.plusDays(1));
            holidayShifted = true;
        } else if (receivedLocal.toLocalTime().isAfter(LocalTime.of(effectiveCutoffHour, 0))) {
            dispatchDate = nextOperatingDay(profile, dispatchDate.plusDays(1));
            holidayShifted = isHoliday(profile.regionCode(), initialDate.plusDays(1));
        }

        ZonedDateTime cutoffLocal =
                ZonedDateTime.of(dispatchDate, LocalTime.of(effectiveCutoffHour, 0), profile.zoneId());
        int effectiveHours = computeEffectiveTransitHours(
                regionCode,
                originZone,
                destinationZone,
                tier,
                internationalCrossBorder,
                dispatchDate);

        Instant commitDeadline = advanceByOperatingHours(profile, cutoffLocal, effectiveHours);
        int peakBuffer = peak == null ? 0 : peak.extraTransitHours();
        String peakLabel = peak == null ? "NONE" : peak.label();
        return new DeadlineAssessment(
                cutoffLocal.toInstant(),
                commitDeadline,
                effectiveHours,
                peakBuffer,
                holidayShifted,
                peakLabel);
    }

    private Instant advanceByOperatingHours(
            RegionProfile profile,
            ZonedDateTime startLocal,
            int transitHours) {
        ZonedDateTime cursor = startLocal;
        int remaining = transitHours;
        while (remaining > 0) {
            cursor = cursor.plusHours(1);
            if (isOperatingDay(profile, cursor.toLocalDate())) {
                remaining--;
            }
        }
        return cursor.toInstant();
    }

    public BreachSeverity classifyBreachSeverity(
            Instant commitDeadlineUtc,
            Instant observedOrProjectedUtc,
            CarrierTier tier) {
        Objects.requireNonNull(commitDeadlineUtc, "commitDeadlineUtc");
        Objects.requireNonNull(observedOrProjectedUtc, "observedOrProjectedUtc");
        Objects.requireNonNull(tier, "tier");

        long deltaMinutes = Duration.between(commitDeadlineUtc, observedOrProjectedUtc).toMinutes();
        int graceMinutes = tierGraceMinutes.getOrDefault(tier, 60);
        if (deltaMinutes <= -240) {
            return BreachSeverity.ON_TRACK;
        }
        if (deltaMinutes <= 0) {
            return BreachSeverity.WATCH;
        }
        if (deltaMinutes <= graceMinutes) {
            return BreachSeverity.AT_RISK;
        }
        if (deltaMinutes <= graceMinutes * 4L) {
            return BreachSeverity.BREACHED;
        }
        return BreachSeverity.CRITICAL_BREACH;
    }

    public int estimateColdChainDryIcePacks(int transitHours, int minTempCelsius) {
        if (transitHours <= 0) {
            throw new IllegalArgumentException("transitHours must be positive");
        }
        int basePacks = (transitHours + 11) / 12;
        if (minTempCelsius <= -15) {
            return Math.max(2, basePacks * 2);
        }
        if (minTempCelsius <= 0) {
            return Math.max(1, basePacks + 1);
        }
        return Math.max(1, basePacks);
    }

    public long remainingSlaMinutes(Instant commitDeadlineUtc, Instant nowUtc) {
        Objects.requireNonNull(commitDeadlineUtc, "commitDeadlineUtc");
        Objects.requireNonNull(nowUtc, "nowUtc");
        return Duration.between(nowUtc, commitDeadlineUtc).toMinutes();
    }

    public int normalizeRetentionDays(int requestedRetentionDays) {
        if (requestedRetentionDays <= 0) {
            return DEFAULT_RETENTION_DAYS;
        }
        return Math.min(requestedRetentionDays, MAX_RETENTION_DAYS);
    }

    public long computeRetentionWindowMs(int retentionDays) {
        int normalizedDays = normalizeRetentionDays(retentionDays);
        long retentionMs = (long) normalizedDays * 24L * 60L * 60L * 1000L;
        return retentionMs;
    }

    public long computeRetentionExpiryEpochMs(long createdAtEpochMs, int retentionDays) {
        if (createdAtEpochMs <= 0L) {
            throw new IllegalArgumentException("createdAtEpochMs must be positive");
        }
        long retentionMs = computeRetentionWindowMs(retentionDays);
        return createdAtEpochMs + retentionMs;
    }

    public boolean isArchiveRecordExpired(long createdAtEpochMs, int retentionDays, long nowEpochMs) {
        long expiryEpochMs = computeRetentionExpiryEpochMs(createdAtEpochMs, retentionDays);
        return nowEpochMs >= expiryEpochMs;
    }
}
