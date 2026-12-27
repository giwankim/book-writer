package waybill.label;

import java.lang.ref.SoftReference;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps finished labels off the heap, for as long as memory allows. */
public final class SoftDirectLabelCache implements LabelCache {
    private final Map<String, SoftReference<ByteBuffer>> labels =
            new ConcurrentHashMap<>();
    private final LabelPainter painter = new LabelPainter();

    @Override
    public ByteBuffer label(String trackingId) {
        SoftReference<ByteBuffer> cached = labels.get(trackingId);
        ByteBuffer label = cached == null ? null : cached.get();
        if (label == null) {
            label = ByteBuffer.allocateDirect(LabelPainter.LABEL_BYTES);
            painter.paint(trackingId, label);
            labels.put(trackingId, new SoftReference<>(label));
        }
        return label.asReadOnlyBuffer();
    }
}
