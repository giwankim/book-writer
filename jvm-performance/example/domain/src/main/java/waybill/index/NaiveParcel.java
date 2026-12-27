package waybill.index;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import waybill.domain.ParcelView;
import waybill.domain.Scan;

final class NaiveParcel {
    private final String trackingId;
    private final Integer weightGrams;
    private final List<Scan> scans = new ArrayList<>();
    private final Map<String, String> notes = new HashMap<>();

    NaiveParcel(String trackingId, Integer weightGrams) {
        this.trackingId = trackingId;
        this.weightGrams = weightGrams;
    }

    synchronized void add(Scan scan) {
        scans.add(scan);
    }

    synchronized ParcelView view() {
        return new ParcelView(trackingId, weightGrams, List.copyOf(scans));
    }
}
