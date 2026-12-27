package waybill.domain;

import java.util.List;

public record ParcelView(
        String trackingId, int weightGrams, List<Scan> scans) {

    public Scan lastScan() {
        return scans.isEmpty() ? null : scans.getLast();
    }
}
