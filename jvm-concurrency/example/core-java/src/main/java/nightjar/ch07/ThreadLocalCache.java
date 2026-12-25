package nightjar.ch07;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** A "one per thread" cache, used by 1,000 tasks on two kinds of executor. */
public final class ThreadLocalCache {
    static int buffersCreated(ExecutorService executor) {
        AtomicInteger created = new AtomicInteger();
        ThreadLocal<byte[]> buffer = ThreadLocal.withInitial(() -> {
            created.incrementAndGet();
            return new byte[64 * 1024];
        });
        try (executor) {
            for (int i = 0; i < 1_000; i++) {
                executor.submit(() -> buffer.get().length);
            }
        }
        return created.get();
    }

    public static void main(String[] args) {
        System.out.println("pool of 10 threads:          "
                + buffersCreated(Executors.newFixedThreadPool(10)) + " buffers");
        System.out.println("one virtual thread per task: "
                + buffersCreated(Executors.newVirtualThreadPerTaskExecutor()) + " buffers");
    }
}
