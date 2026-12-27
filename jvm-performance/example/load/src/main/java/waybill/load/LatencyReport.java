package waybill.load;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import org.HdrHistogram.ConcurrentHistogram;
import org.HdrHistogram.Histogram;
import waybill.load.RequestMix.Kind;

/** Latencies in microseconds, for all requests and for each kind. */
public final class LatencyReport {
    private static final String ROW = "%-10s %,9d %9.2f %9.2f %9.2f %9.2f%n";

    private final Histogram all = new ConcurrentHistogram(3);
    private final Map<Kind, Histogram> kinds = new EnumMap<>(Kind.class);
    private final LongAdder serverErrors = new LongAdder();
    private final LongAdder unanswered = new LongAdder();

    public LatencyReport() {
        for (Kind kind : Kind.values()) {
            kinds.put(kind, new ConcurrentHistogram(3));
        }
    }

    public void record(Kind kind, int status, long nanos) {
        long micros = TimeUnit.NANOSECONDS.toMicros(nanos);
        all.recordValue(micros);
        kinds.get(kind).recordValue(micros);
        if (status == 0) unanswered.increment();
        if (status >= 500) serverErrors.increment();
    }

    public void print(String title) {
        System.out.println(title);
        System.out.printf("%-10s %9s %9s %9s %9s %9s%n",
                "ms", "count", "p50", "p99", "p99.9", "max");
        print("all", all);
        kinds.forEach((kind, latencies) ->
                print(kind.name().toLowerCase(), latencies));
        System.out.printf("5xx: %,d   no answer: %,d%n",
                serverErrors.sum(), unanswered.sum());
    }

    private static void print(String name, Histogram latencies) {
        if (latencies.getTotalCount() > 0) {
            System.out.printf(ROW, name, latencies.getTotalCount(),
                    millis(latencies, 50), millis(latencies, 99),
                    millis(latencies, 99.9),
                    latencies.getMaxValue() / 1000.0);
        }
    }

    private static double millis(Histogram latencies, double percentile) {
        return latencies.getValueAtPercentile(percentile) / 1000.0;
    }
}
