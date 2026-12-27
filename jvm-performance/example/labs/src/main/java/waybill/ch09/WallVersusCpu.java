package waybill.ch09;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import waybill.eta.EtaEstimator;
import waybill.eta.LegHistory;
import waybill.eta.ListEtaEstimator;
import waybill.sample.SampleNetwork;

public class WallVersusCpu {
    static final EtaEstimator ESTIMATOR = new ListEtaEstimator();
    static final List<LegHistory> LEGS = SampleNetwork.legHistories()
            .values().stream().flatMap(List::stream).toList();

    static long arrivalsBoard() throws InterruptedException {
        long minutes = 0;
        for (LegHistory leg : LEGS.subList(0, 200)) {
            minutes += ESTIMATOR.estimate(leg).getP50Minutes();
        }
        return minutes + askCourier();
    }

    /** Stands in for a call to a courier that answers after 80 ms. */
    static int askCourier() throws InterruptedException {
        Thread.sleep(80);
        return 1;
    }

    public static void main(String[] args) throws Exception {
        var requests = new LongAdder();
        var busy = new LongAdder();
        long end = System.nanoTime() + 20_000_000_000L;
        try (var handlers = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                handlers.submit(() -> {
                    while (System.nanoTime() < end) {
                        long start = System.nanoTime();
                        arrivalsBoard();
                        busy.add(System.nanoTime() - start);
                        requests.increment();
                    }
                    return null;
                });
            }
        }
        System.out.printf("%,d requests, %.1f ms each%n",
                requests.sum(), busy.sum() / 1e6 / requests.sum());
    }
}
