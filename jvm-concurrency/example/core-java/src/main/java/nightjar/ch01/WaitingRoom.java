package nightjar.ch01;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import nightjar.common.Console;

/** 100 requests arrive at once. Each one waits 100 ms for something slow. */
public final class WaitingRoom {
    static void serve(int workers) throws Exception {
        List<Long> responseTimes = new ArrayList<>();
        long total;
        try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
            long arrival = System.nanoTime();
            List<Future<Long>> requests = new ArrayList<>();
            for (int i = 0; i < 100; i++) {
                requests.add(pool.submit(() -> {
                    Thread.sleep(100);
                    return Console.millisSince(arrival); // includes time spent in line
                }));
            }
            for (Future<Long> request : requests) {
                responseTimes.add(request.get());
            }
            total = Console.millisSince(arrival);
        }
        Collections.sort(responseTimes);
        System.out.printf("%3d workers: first %d ms, middle %d ms, last %d ms, about %d requests/s%n",
                workers, responseTimes.getFirst(), responseTimes.get(50), responseTimes.getLast(),
                Math.round(100_000.0 / total));
    }

    public static void main(String[] args) throws Exception {
        serve(10);
        serve(100);
    }
}
