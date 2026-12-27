package waybill.ch05;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import waybill.eta.LegHistory;
import waybill.eta.ListEtaEstimator;
import waybill.index.NaiveIndex;
import waybill.sample.ParcelFeed;
import waybill.sample.SampleNetwork;

public class ZgcHeadroom {
    private static final int THREADS =
            Runtime.getRuntime().availableProcessors();
    private static final int ESTIMATES = 40_000;

    static volatile Object latest;

    public static void main(String[] args) throws InterruptedException {
        var index = new NaiveIndex();
        ParcelFeed.fill(index);
        LegHistory leg = SampleNetwork.legHistories().get("BER-01").get(0);

        long cpu = processCpu();
        long start = System.nanoTime();
        var threads = new ArrayList<Thread>();
        for (int i = 0; i < THREADS; i++) {
            threads.add(Thread.ofPlatform().name("burst-" + i)
                    .start(() -> estimate(leg)));
        }
        for (Thread thread : threads) {
            thread.join();
        }
        System.out.printf(
                "%d parcels, %,d estimates in %.1f s, CPU %.1f s%n",
                index.size(), THREADS * ESTIMATES,
                (System.nanoTime() - start) / 1e9,
                (processCpu() - cpu) / 1e9);
    }

    private static void estimate(LegHistory leg) {
        var estimator = new ListEtaEstimator();
        for (int i = 0; i < ESTIMATES; i++) {
            latest = estimator.estimate(leg);
        }
    }

    private static long processCpu() {
        return ((OperatingSystemMXBean) ManagementFactory
                .getOperatingSystemMXBean()).getProcessCpuTime();
    }
}
