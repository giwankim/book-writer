package nightjar.ch06;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Run it as a single file on two JDKs: java PinningDemo.java */
public final class PinningDemo {
    public static void main(String[] args) {
        long start = System.nanoTime();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 40; i++) {
                Object ownLock = new Object(); // nobody competes for it
                executor.submit(() -> {
                    synchronized (ownLock) {
                        Thread.sleep(500);
                    }
                    return null;
                });
            }
        }
        System.out.printf("JDK %d, %d processors: 40 tasks of 500 ms took %d ms%n",
                Runtime.version().feature(), Runtime.getRuntime().availableProcessors(),
                (System.nanoTime() - start) / 1_000_000);
    }
}
