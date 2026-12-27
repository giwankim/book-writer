package waybill.load;

import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A fixed number of clients. Each one sends its next request only after
 * the last answer has come, and times it from the moment it was sent.
 */
public final class ClosedLoopLoad {
    private final Client client = new Client();
    private final LatencyReport report = new LatencyReport();
    private final AtomicLong next = new AtomicLong();
    private final LoadOptions options;
    private final RequestMix mix;
    private final long recordFrom;
    private final long end;

    private ClosedLoopLoad(LoadOptions options) {
        this.options = options;
        mix = new RequestMix(options.base(), options.parcels());
        recordFrom = System.nanoTime() + options.warmup() * 1_000_000_000L;
        end = recordFrom + options.duration() * 1_000_000_000L;
    }

    private Void send() throws InterruptedException {
        while (System.nanoTime() < end) {
            long n = next.getAndIncrement();
            var request = mix.request(n);
            long sent = System.nanoTime();
            int status = client.send(request);
            if (sent >= recordFrom) {
                report.record(mix.kind(n), status,
                        System.nanoTime() - sent);
            }
            Thread.sleep(options.thinkMillis());
        }
        return null;
    }

    public static void main(String[] args) {
        LoadOptions options = LoadOptions.parse(args);
        var load = new ClosedLoopLoad(options);
        try (load.client;
             var clients = Executors.newFixedThreadPool(
                     options.connections())) {
            for (int i = 0; i < options.connections(); i++) {
                clients.submit(load::send);
            }
        }
        load.report.print("closed loop, %d clients, %d ms between requests"
                .formatted(options.connections(), options.thinkMillis()));
    }
}
