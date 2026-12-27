package waybill.index;

import java.time.Instant;
import waybill.domain.Scan;
import waybill.domain.ScanType;

/** A scan in one long: 40 bits of seconds, 16 of hub, 8 of type. */
final class PackedScan {
    private static final ScanType[] TYPES = ScanType.values();

    private PackedScan() {}

    static long pack(long epochSecond, int hubId, ScanType type) {
        return epochSecond << 24 | (long) hubId << 8 | type.ordinal();
    }

    static Scan unpack(long packed, HubCodes hubs) {
        return new Scan(hubs.codeOf((int) (packed >>> 8) & 0xFFFF),
                Instant.ofEpochSecond(packed >>> 24),
                TYPES[(int) packed & 0xFF]);
    }
}
