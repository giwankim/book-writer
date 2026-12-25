package nightjar.common;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/** An in-process supplier with a fixed latency. It counts what happened to each call. */
public final class FakeSupplier implements QuoteSupplier {
    private final String name;
    private final Duration latency;
    private final int cents;
    private final boolean down;
    private final int maxConcurrent;

    private final AtomicInteger started = new AtomicInteger();
    private final AtomicInteger completed = new AtomicInteger();
    private final AtomicInteger interrupted = new AtomicInteger();
    private final AtomicInteger rejected = new AtomicInteger();
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger peak = new AtomicInteger();

    private FakeSupplier(String name, Duration latency, int cents, boolean down, int maxConcurrent) {
        this.name = name;
        this.latency = latency;
        this.cents = cents;
        this.down = down;
        this.maxConcurrent = maxConcurrent;
    }

    public static FakeSupplier aurora() {
        return new FakeSupplier("aurora", Duration.ofMillis(150), 14900, false, Integer.MAX_VALUE);
    }

    public static FakeSupplier birch() {
        return new FakeSupplier("birch", Duration.ofMillis(250), 13900, false, Integer.MAX_VALUE);
    }

    public static FakeSupplier cobalt() {
        return new FakeSupplier("cobalt", Duration.ofMillis(400), 12900, false, Integer.MAX_VALUE);
    }

    public static FakeSupplier birchDown() {
        return new FakeSupplier("birch", Duration.ofMillis(100), 13900, true, Integer.MAX_VALUE);
    }

    public static FakeSupplier cobaltLimited(int maxConcurrent, Duration latency) {
        return new FakeSupplier("cobalt", latency, 12900, false, maxConcurrent);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Quote quote(String hotelId) throws InterruptedException {
        int now = running.incrementAndGet();
        try {
            if (now > maxConcurrent) {
                rejected.incrementAndGet();
                throw new SupplierBusyException(name + ": too many concurrent calls");
            }
            started.incrementAndGet();
            peak.accumulateAndGet(now, Math::max);
            Thread.sleep(latency);
            if (down) {
                throw new SupplierException(name + " is down");
            }
            completed.incrementAndGet();
            return new Quote(name, hotelId, cents);
        } catch (InterruptedException e) {
            interrupted.incrementAndGet();
            throw e;
        } finally {
            running.decrementAndGet();
        }
    }

    public CallStats stats() {
        return new CallStats(started.get(), completed.get(), interrupted.get(), rejected.get(), peak.get());
    }
}
