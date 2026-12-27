package waybill.load;

import java.net.http.HttpRequest;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongFunction;
import waybill.load.RequestMix.Kind;

/**
 * Sends requests on a fixed schedule and times each one from the moment
 * it was due, not from the moment it was sent.
 */
public final class OpenLoopLoad {
    private static final long SPIN_NANOS = 50_000;

    private final Client client;
    private final LongFunction<Kind> kinds;
    private final LongFunction<HttpRequest> requests;
    private final LatencyReport report;
    private final AtomicLong next = new AtomicLong();
    private final long interval;
    private final long unrecorded;
    private final long total;
    private long start;

    OpenLoopLoad(Client client, int rate, LoadOptions options,
                 LongFunction<Kind> kinds,
                 LongFunction<HttpRequest> requests, LatencyReport report) {
        this.client = client;
        this.kinds = kinds;
        this.requests = requests;
        this.report = report;
        interval = 1_000_000_000L / rate;
        unrecorded = (long) rate * options.warmup();
        total = unrecorded + (long) rate * options.duration();
    }

    void run(int connections) {
        start = System.nanoTime();
        try (var senders = Executors.newFixedThreadPool(connections)) {
            for (int i = 0; i < connections; i++) {
                senders.submit(this::send);
            }
        }
    }

    private Void send() throws InterruptedException {
        long n;
        while ((n = next.getAndIncrement()) < total) {
            HttpRequest request = requests.apply(n);
            long due = start + n * interval;
            waitUntil(due);
            int status = client.send(request);
            if (n >= unrecorded) {
                report.record(kinds.apply(n), status,
                        System.nanoTime() - due);
            }
        }
        return null;
    }

    /** A long sleep can end milliseconds late, so sleep by halves. */
    static void waitUntil(long due) {
        long left;
        while ((left = due - System.nanoTime()) > 0) {
            if (left > SPIN_NANOS) {
                LockSupport.parkNanos(left / 2);
            } else {
                Thread.onSpinWait();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        LoadOptions options = LoadOptions.parse(args);
        var mix = new RequestMix(options.base(), options.parcels());
        var report = new LatencyReport();
        try (var client = new Client()) {
            var main = new OpenLoopLoad(client, options.rate(), options,
                    mix::kind, mix::request, report);
            Thread labels = Thread.ofPlatform().start(() ->
                    sendLabels(client, options, mix, report));
            main.run(options.connections());
            labels.join();
        }
        Instant end = Instant.now();
        System.out.println("measured from "
                + end.minusSeconds(options.duration()) + " to " + end);
        report.print("open loop, %,d requests/s, %d s after %d s of warm-up"
                .formatted(options.rate(), options.duration(),
                        options.warmup()));
    }

    private static void sendLabels(Client client, LoadOptions options,
                                   RequestMix mix, LatencyReport report) {
        if (options.labelRate() > 0) {
            new OpenLoopLoad(client, options.labelRate(), options,
                    n -> Kind.LABEL, mix::label, report)
                    .run(options.connections());
        }
    }
}
