package waybill.page;

import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.eta.EtaRange;

public final class LeanPageRenderer implements PageRenderer {
    private static final int HEAD = 160;
    private static final int PER_SCAN = 80;

    @Override
    public String render(ParcelView parcel, EtaRange eta) {
        Scan last = parcel.lastScan();
        var json = new StringBuilder(
                HEAD + PER_SCAN * parcel.scans().size());
        json.append("{\"trackingId\":\"").append(parcel.trackingId())
            .append("\",\"weightGrams\":").append(parcel.weightGrams())
            .append(",\"status\":\"")
            .append(last == null ? "REGISTERED" : last.type().name())
            .append("\",\"etaP50Minutes\":").append(eta.getP50Minutes())
            .append(",\"etaP90Minutes\":").append(eta.getP90Minutes())
            .append(",\"scans\":[");
        for (int i = 0; i < parcel.scans().size(); i++) {
            if (i > 0) json.append(',');
            append(json, parcel.scans().get(i));
        }
        return json.append("]}").toString();
    }

    private void append(StringBuilder json, Scan scan) {
        json.append("{\"hub\":\"").append(scan.hub())
            .append("\",\"at\":\"").append(scan.at())
            .append("\",\"type\":\"").append(scan.type().name())
            .append("\"}");
    }
}
