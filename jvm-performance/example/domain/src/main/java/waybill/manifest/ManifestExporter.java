package waybill.manifest;

import java.io.IOException;
import java.io.OutputStream;

public interface ManifestExporter {
    void export(String hub, OutputStream out) throws IOException;
}
