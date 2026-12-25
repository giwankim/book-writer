package nightjar.ch06;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Prints which carrier thread runs a virtual thread before and after it waits. */
public final class CarrierWatch {
    public static void main(String[] args) throws Exception {
        Set<String> carriers = ConcurrentHashMap.newKeySet();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 1_000; i++) {
                int n = i;
                executor.submit(() -> {
                    String before = Thread.currentThread().toString();
                    Thread.sleep(100);
                    String after = Thread.currentThread().toString();
                    carriers.add(carrier(before));
                    carriers.add(carrier(after));
                    if (n < 3) {
                        System.out.println(before + "  ->  " + carrier(after));
                    }
                    return null;
                });
            }
        }
        System.out.printf("1000 virtual threads ran on %d carriers (%d processors)%n",
                carriers.size(), Runtime.getRuntime().availableProcessors());
    }

    /** VirtualThread[#29]/runnable@ForkJoinPool-1-worker-1 -> worker-1 */
    private static String carrier(String thread) {
        return thread.substring(thread.indexOf("worker-"));
    }
}
