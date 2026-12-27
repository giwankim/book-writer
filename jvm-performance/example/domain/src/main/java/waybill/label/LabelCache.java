package waybill.label;

import java.nio.ByteBuffer;

public interface LabelCache {
    ByteBuffer label(String trackingId);
}
