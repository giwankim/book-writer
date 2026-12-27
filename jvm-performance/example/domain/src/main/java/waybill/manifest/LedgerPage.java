package waybill.manifest;

import java.io.IOException;
import java.util.Arrays;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;

/** One row per long: 40 bits of parcel, 21 of seconds, 3 of type. */
final class LedgerPage {
    private static final ScanType[] TYPES = ScanType.values();
    private static final int MAX_SECONDS = (1 << 21) - 1;

    private long[] rows = new long[256];
    private int size;

    synchronized void add(long parcel, long seconds, ScanType type) {
        if (seconds < 0 || seconds > MAX_SECONDS) {
            throw new IllegalArgumentException("scan outside the period");
        }
        if (size == rows.length) {
            rows = Arrays.copyOf(rows, size + size / 2);
        }
        rows[size++] = parcel << 24 | seconds << 3 | type.ordinal();
    }

    synchronized int size() {
        return size;
    }

    void forEach(long openedAt, HubLedger.RowVisitor visitor)
            throws IOException {
        long[] snapshot;
        int count;
        synchronized (this) {
            snapshot = rows;
            count = size;
        }
        for (int i = 0; i < count; i++) {
            long row = snapshot[i];
            visitor.row(TrackingIds.format(row >>> 24),
                    openedAt + (row >>> 3 & MAX_SECONDS),
                    TYPES[(int) row & 7]);
        }
    }
}
