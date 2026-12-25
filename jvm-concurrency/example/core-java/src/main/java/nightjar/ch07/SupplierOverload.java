package nightjar.ch07;

import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import nightjar.common.*;

/** 200 virtual threads call a supplier that accepts 10 calls at a time. */
public final class SupplierOverload {
    interface Caller {
        Quote call(FakeSupplier cobalt) throws Exception;
    }

    static Quote unlimited(FakeSupplier cobalt) throws InterruptedException {
        return cobalt.quote("h-42");
    }

    private static final Semaphore cobaltPermits = new Semaphore(10);

    static Quote limited(FakeSupplier cobalt) throws InterruptedException {
        cobaltPermits.acquire();
        try {
            return cobalt.quote("h-42");
        } finally {
            cobaltPermits.release();
        }
    }

    static Quote limitedWithPatience(FakeSupplier cobalt) throws InterruptedException, TimeoutException {
        if (!cobaltPermits.tryAcquire(300, TimeUnit.MILLISECONDS)) {
            throw new TimeoutException("no permit for cobalt within 300 ms");
        }
        try {
            return cobalt.quote("h-42");
        } finally {
            cobaltPermits.release();
        }
    }

    static void run(String label, Caller caller) {
        FakeSupplier cobalt = FakeSupplier.cobaltLimited(10, Duration.ofMillis(50));
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger busy = new AtomicInteger();
        AtomicInteger gaveUp = new AtomicInteger();
        long start = System.nanoTime();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                executor.submit(() -> {
                    try {
                        caller.call(cobalt);
                        ok.incrementAndGet();
                    } catch (SupplierBusyException e) {
                        busy.incrementAndGet();
                    } catch (TimeoutException e) {
                        gaveUp.incrementAndGet();
                    }
                    return null;
                });
            }
        }
        System.out.printf("%-22s ok=%d rejected=%d gaveUp=%d maxConcurrent=%d, %d ms%n",
                label, ok.get(), busy.get(), gaveUp.get(), cobalt.stats().maxConcurrent(),
                Console.millisSince(start));
    }

    public static void main(String[] args) {
        run("no limit:", SupplierOverload::unlimited);
        run("semaphore:", SupplierOverload::limited);
        run("semaphore, 300 ms max:", SupplierOverload::limitedWithPatience);
    }
}
