package waybill.manifest;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public final class StreamingManifestExporter implements ManifestExporter {
    private final HubLedger ledger;

    public StreamingManifestExporter(HubLedger ledger) {
        this.ledger = ledger;
    }

    @Override
    public void export(String hub, OutputStream out) throws IOException {
        var csv = new BufferedWriter(
                new OutputStreamWriter(out, StandardCharsets.UTF_8));
        csv.write("tracking_id,scanned_at,type\n");
        ledger.forEachRow(hub, (trackingId, epochSecond, type) ->
                csv.append(trackingId).append(',')
                   .append(Long.toString(epochSecond)).append(',')
                   .append(type.name()).append('\n'));
        csv.flush();
    }
}
