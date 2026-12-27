package waybill.ch04;

import java.lang.ref.SoftReference;
import java.util.HashMap;
import java.util.Map;

public class SoftCache {
    private static final int LABEL_BYTES = 40_000;
    private static final int LABELS = 40_000;

    public static void main(String[] args) throws InterruptedException {
        Map<Integer, SoftReference<byte[]>> labels = new HashMap<>();
        System.out.println(" added   cached   used heap");
        for (int n = 1; n <= LABELS; n++) {
            labels.put(n, new SoftReference<>(new byte[LABEL_BYTES]));
            if (n % 10 == 0) {
                Thread.sleep(1);
            }
            if (n % 4_000 == 0) {
                System.out.printf("%6d   %6d   %6d MB%n", n,
                        cached(labels), usedMegabytes());
            }
        }
    }

    private static long cached(Map<?, SoftReference<byte[]>> labels) {
        return labels.values().stream()
                .filter(label -> !label.refersTo(null))
                .count();
    }

    private static long usedMegabytes() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) >> 20;
    }
}
