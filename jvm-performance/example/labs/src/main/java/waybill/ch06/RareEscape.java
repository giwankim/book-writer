package waybill.ch06;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.SplittableRandom;

public class RareEscape {
    private static final int CALLS = 100_000_000;
    private static final int PARCELS = 1 << 20;
    private static final ThreadMXBean THREADS =
            (ThreadMXBean) ManagementFactory.getThreadMXBean();

    record Weighing(int grams, int limit) {
        boolean tooHeavy() {
            return grams > limit;
        }
    }

    static Weighing lastRejected;

    static int check(int grams) {
        var weighing = new Weighing(grams, 30_000);
        if (weighing.tooHeavy()) {
            lastRejected = weighing;
            return 0;
        }
        return weighing.grams();
    }

    static long weigh(int[] parcels) {
        long total = 0;
        for (int i = 0; i < CALLS; i++) {
            total += check(parcels[i % PARCELS]);
        }
        return total;
    }

    static int[] parcels(int tooHeavyEvery) {
        int[] parcels = new SplittableRandom(1)
                .ints(PARCELS, 200, 20_000).toArray();
        for (int i = 1; i <= PARCELS && tooHeavyEvery > 0; i++) {
            if (i % tooHeavyEvery == 0) parcels[i - 1] = 31_000;
        }
        return parcels;
    }

    public static void main(String[] args) {
        weigh(parcels(0));
        for (String arg : args) {
            int[] parcels = parcels(Integer.parseInt(arg));
            long before = THREADS.getCurrentThreadAllocatedBytes();
            long grams = weigh(parcels);
            long bytes =
                    THREADS.getCurrentThreadAllocatedBytes() - before;
            System.out.printf("1 in %-9s too heavy: %5.2f B/call%n",
                    arg, (double) bytes / CALLS);
            if (grams < 0) throw new AssertionError();
        }
    }
}
