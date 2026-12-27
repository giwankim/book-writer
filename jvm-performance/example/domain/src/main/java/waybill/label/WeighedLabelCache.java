package waybill.label;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.nio.ByteBuffer;

public final class WeighedLabelCache implements LabelCache {
    private final LabelPainter painter = new LabelPainter();
    private final LoadingCache<String, ByteBuffer> labels;

    public WeighedLabelCache(long maxBytes) {
        labels = Caffeine.newBuilder()
                .maximumWeight(maxBytes)
                .weigher((String id, ByteBuffer label) -> label.capacity())
                .build(this::paint);
    }

    @Override
    public ByteBuffer label(String trackingId) {
        return labels.get(trackingId).asReadOnlyBuffer();
    }

    private ByteBuffer paint(String trackingId) {
        var label = ByteBuffer.allocate(LabelPainter.LABEL_BYTES);
        painter.paint(trackingId, label);
        return label;
    }
}
