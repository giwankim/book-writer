package waybill.ch07;

import java.lang.ref.SoftReference;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public class DirectLimit {
    private static final int LABEL_BYTES = 40_000;
    private static final int LABELS = 20_000;

    public static void main(String[] args) {
        boolean cached = args[0].equals("cache");
        List<SoftReference<ByteBuffer>> cache = new ArrayList<>();
        int painted = 0;
        try {
            while (painted < LABELS) {
                var label = ByteBuffer.allocateDirect(LABEL_BYTES);
                painted++;
                if (cached) {
                    cache.add(new SoftReference<>(label));
                }
            }
        } catch (OutOfMemoryError e) {
            System.out.println(e);
        }
        System.out.printf("%,d labels painted, %,d still cached%n",
                painted, cache.stream()
                        .filter(label -> label.get() != null).count());
        System.out.println("still running");
    }
}
