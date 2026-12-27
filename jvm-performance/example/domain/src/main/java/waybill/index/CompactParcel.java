package waybill.index;

import java.util.Arrays;
import java.util.List;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.TrackingIds;

final class CompactParcel {
    private final long id;
    private final int weightGrams;
    private int scanCount;
    private long[] scans = new long[4];

    CompactParcel(long id, int weightGrams) {
        this.id = id;
        this.weightGrams = weightGrams;
    }

    void add(long packedScan) {
        if (scanCount == scans.length) {
            scans = Arrays.copyOf(scans, scanCount * 2);
        }
        scans[scanCount++] = packedScan;
    }

    ParcelView view(HubCodes hubs) {
        var unpacked = new Scan[scanCount];
        for (int i = 0; i < scanCount; i++) {
            unpacked[i] = PackedScan.unpack(scans[i], hubs);
        }
        return new ParcelView(TrackingIds.format(id), weightGrams,
                List.of(unpacked));
    }
}
