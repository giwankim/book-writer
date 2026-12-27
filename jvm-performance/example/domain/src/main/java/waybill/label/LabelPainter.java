package waybill.label;

import java.nio.ByteBuffer;

/** Stands in for a real renderer: 400 x 800 pixels, one bit each. */
public final class LabelPainter {
    public static final int LABEL_BYTES = 40_000;

    public void paint(String trackingId, ByteBuffer image) {
        int bar = 0;
        while (image.hasRemaining()) {
            char digit = trackingId.charAt(bar++ % trackingId.length());
            image.put((byte) (digit * 31 + bar / 50));
        }
        image.flip();
    }
}
