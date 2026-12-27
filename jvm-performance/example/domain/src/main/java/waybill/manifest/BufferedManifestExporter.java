package waybill.manifest;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class BufferedManifestExporter implements ManifestExporter {
    private final HubLedger ledger;

    public BufferedManifestExporter(HubLedger ledger) {
        this.ledger = ledger;
    }

    @Override
    public void export(String hub, OutputStream out) throws IOException {
        var csv = new StringBuilder("tracking_id,scanned_at,type\n");
        ledger.forEachRow(hub, (trackingId, epochSecond, type) ->
                csv.append(trackingId).append(',')
                   .append(epochSecond).append(',')
                   .append(type.name()).append('\n'));
        out.write(csv.toString().getBytes(StandardCharsets.UTF_8));
    }
}
