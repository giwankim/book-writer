package waybill.domain;

import java.time.Instant;

public record Scan(String hub, Instant at, ScanType type) {}
