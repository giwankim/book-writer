package waybill.index;

import java.time.Instant;
import waybill.domain.ParcelView;
import waybill.domain.ScanType;

public interface TrackingIndex {
    void register(String trackingId, int weightGrams);

    void addScan(String trackingId, String hub, Instant at, ScanType type);

    /** Returns null when the parcel is unknown. */
    ParcelView find(String trackingId);

    void remove(String trackingId);

    int size();
}
