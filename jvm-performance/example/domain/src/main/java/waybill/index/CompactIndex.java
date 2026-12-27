package waybill.index;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.time.Instant;
import waybill.domain.ParcelView;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;

public final class CompactIndex implements TrackingIndex {
    private final Long2ObjectOpenHashMap<CompactParcel> parcels =
            new Long2ObjectOpenHashMap<>();
    private final HubCodes hubs = new HubCodes();

    @Override
    public synchronized void register(String trackingId, int weightGrams) {
        long id = TrackingIds.parse(trackingId);
        if (!parcels.containsKey(id)) {
            parcels.put(id, new CompactParcel(id, weightGrams));
        }
    }

    @Override
    public synchronized void addScan(String trackingId, String hub,
                                     Instant at, ScanType type) {
        CompactParcel parcel = parcels.get(TrackingIds.parse(trackingId));
        if (parcel != null) {
            parcel.add(PackedScan.pack(
                    at.getEpochSecond(), hubs.idOf(hub), type));
        }
    }

    @Override
    public synchronized ParcelView find(String trackingId) {
        CompactParcel parcel = parcels.get(TrackingIds.parse(trackingId));
        return parcel == null ? null : parcel.view(hubs);
    }

    @Override
    public synchronized void remove(String trackingId) {
        parcels.remove(TrackingIds.parse(trackingId));
    }

    @Override
    public synchronized int size() {
        return parcels.size();
    }
}
