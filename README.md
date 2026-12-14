# meridian-dispatch

Standalone Java 17 multi-tenant warehouse logistics, carrier routing, and document scheduler corpus for polyglot code-review evaluation. Uses only the JDK 17 standard library with zero external dependencies.

## Corpus Layout

- `src/main/java/com/meridian/config/` — carrier tiers, tenant limits, and dispatch config
- `src/main/java/com/meridian/auth/` — actor roles, auth context, and tenant guards
- `src/main/java/com/meridian/inventory/` — SKU catalog, stock allocator, and dock slot allocator
- `src/main/java/com/meridian/routing/` — route keys, zone matrix loader, carrier selector, and timestamp formatters
- `src/main/java/com/meridian/cache/` — per-tenant route plan cache and hit/miss stats
- `src/main/java/com/meridian/storage/` — shipment repository, packing slip document store, label templates, and CSV archive exporter
- `src/main/java/com/meridian/scheduler/` — wave executor, worker pool, dock scheduler, reconciliation job, nightly export task, and SLA deadline calculator
- `src/main/java/com/meridian/metrics/` — audit log encoder and dispatch counters
- `src/main/java/com/meridian/api/` — dispatch controller, packing slip handler, and shipment search service
- `src/test/java/com/meridian/BaseInvariantsTest.java` — executable invariant suite (`java -ea`)

## Local Verification

Compile and run the base invariant suite on JDK 17:

```bash
./scripts/test.sh
```

## Pull-Request Branches (`pr/md-01-*` through `pr/md-12-*`)

- `pr/md-01-stock-allocator-fast-path` (bug, multi-hop): Simplify stock availability fast-path in StockAllocator.reserveUnits
- `pr/md-02-manifest-label-shared-date-format` (bug, multi-hop): Reuse static SimpleDateFormat instance in ManifestLabelFormatter
- `pr/md-03-cold-chain-route-key-packaging` (bug, multi-hop): Add optional packagingSpec metadata to ColdChainRouteKey
- `pr/md-04-document-store-path-lookup` (bug, multi-hop): Streamline relative slip path validation in DocumentStore
- `pr/md-05-zone-matrix-loader-dcl-cache` (bug, multi-hop): Remove volatile modifier on ZoneMatrixLoader cachedMatrix field
- `pr/md-06-shipment-search-global-lookup` (bug, multi-hop): Reuse global tracking lookup in ShipmentSearchService
- `pr/md-07-archive-exporter-writer-lifecycle` (bug, multi-hop): Ensure archive CSV target is opened before empty-batch check
- `pr/md-08-sla-retention-window-calc` (bug, local): Simplify retention window calculation in SlaDeadlineCalculator
- `pr/md-09-arrival-time-shared-formatter` (benign, benign): Share static DateTimeFormatter.ISO_OFFSET_DATE_TIME in ArrivalTimeFormatter
- `pr/md-10-dock-slot-atomic-compute` (benign, benign): Use per-key ConcurrentHashMap.compute in DockSlotAllocator
- `pr/md-11-label-template-path-confinement` (benign, benign): Allow nested tenant template directories with canonical confinement
- `pr/md-12-audit-log-pooled-scratch-buffer` (benign, benign): Use cleared ThreadLocal scratch buffer in AuditLogEncoder
