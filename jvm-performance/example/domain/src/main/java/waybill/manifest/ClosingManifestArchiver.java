package waybill.manifest;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;

public final class ClosingManifestArchiver {
    public byte[] compress(byte[] csv) {
        try (var deflater = new Deflater()) {
            deflater.setInput(csv);
            deflater.finish();
            var out = new ByteArrayOutputStream(csv.length / 4 + 64);
            var buffer = new byte[8192];
            while (!deflater.finished()) {
                int length = deflater.deflate(buffer);
                out.write(buffer, 0, length);
            }
            return out.toByteArray();
        }
    }
}
