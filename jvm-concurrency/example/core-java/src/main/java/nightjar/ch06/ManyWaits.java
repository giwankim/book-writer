package nightjar.ch06;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import nightjar.common.Console;

/** 10,000 tasks that wait, or many tasks that compute. Args: "sleep" or "cpu". */
public final class ManyWaits {
    static volatile long sink;

    static void run(String label, ExecutorService executor, int tasks, Callable<?> task) throws Exception {
        Console.timed(label, () -> {
            try (executor) {
                for (int i = 0; i < tasks; i++) {
                    executor.submit(task);
                }
            } // close() waits for every task
            return null;
        });
    }

    static Object compute() {
        long x = 1;
        for (int i = 1; i < 20_000_000; i++) {
            x = x * 31 + i;
        }
        return sink = x;
    }

    public static void main(String[] args) throws Exception {
        int cores = Runtime.getRuntime().availableProcessors();
        if (args[0].equals("sleep")) {
            Callable<?> wait = () -> { Thread.sleep(100); return null; };
            run("200 platform threads", Executors.newFixedThreadPool(200), 10_000, wait);
            run("one virtual thread per task", Executors.newVirtualThreadPerTaskExecutor(), 10_000, wait);
        } else {
            run("warm-up", Executors.newFixedThreadPool(cores), 200, ManyWaits::compute);
            run(cores + " platform threads", Executors.newFixedThreadPool(cores), 1_000, ManyWaits::compute);
            run("one virtual thread per task", Executors.newVirtualThreadPerTaskExecutor(), 1_000, ManyWaits::compute);
        }
    }
}
