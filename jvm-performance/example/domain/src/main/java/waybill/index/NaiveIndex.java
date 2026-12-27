package waybill.index;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.ScanType;

public final class NaiveIndex implements TrackingIndex {
    private final ConcurrentHashMap<String, NaiveParcel> parcels =
            new ConcurrentHashMap<>();

    @Override
    public void register(String trackingId, int weightGrams) {
        parcels.putIfAbsent(trackingId,
                new NaiveParcel(trackingId, weightGrams));
    }

    @Override
    public void addScan(String trackingId, String hub, Instant at,
                        ScanType type) {
        NaiveParcel parcel = parcels.get(trackingId);
        if (parcel != null) {
            parcel.add(new Scan(hub, at, type));
        }
    }

    @Override
    public ParcelView find(String trackingId) {
        NaiveParcel parcel = parcels.get(trackingId);
        return parcel == null ? null : parcel.view();
    }

    @Override
    public void remove(String trackingId) {
        parcels.remove(trackingId);
    }

    @Override
    public int size() {
        return parcels.size();
    }
}
