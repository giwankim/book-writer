package waybill.page;

import java.util.Optional;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.eta.EtaRange;

public final class ConcatPageRenderer implements PageRenderer {
    @Override
    public String render(ParcelView parcel, EtaRange eta) {
        String status = Optional.ofNullable(parcel.lastScan())
                .map(scan -> scan.type().name())
                .orElse("REGISTERED");
        String json = "{" + text("trackingId", parcel.trackingId());
        json += "," + number("weightGrams", parcel.weightGrams());
        json += "," + text("status", status);
        json += "," + number("etaP50Minutes", eta.getP50Minutes());
        json += "," + number("etaP90Minutes", eta.getP90Minutes());
        json += ",\"scans\":[";
        String separator = "";
        for (Scan scan : parcel.scans()) {
            json += separator + renderScan(scan);
            separator = ",";
        }
        return json + "]}";
    }

    private String renderScan(Scan scan) {
        return "{" + text("hub", scan.hub())
                + "," + text("at", scan.at().toString())
                + "," + text("type", scan.type().name()) + "}";
    }

    private String text(String name, String value) {
        return "\"" + name + "\":\"" + value + "\"";
    }

    private String number(String name, int value) {
        return "\"" + name + "\":" + value;
    }
}
