package waybill.load;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sums up a GC log written with the decorations time,uptime,level,tags.
 * With two instants as further arguments, only the time between them.
 */
public final class GcLogSummary {
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
    private static final Pattern LINE = Pattern.compile(
            "\\[([^]]+)]\\[[^]]+]\\[[^]]+]\\[([^]]+)] GC\\(\\d+\\) (.*)");
    private static final Pattern HEAP = Pattern.compile(
            "(\\d+)M(?:\\(\\d+%\\))?->(\\d+)M");
    private static final Pattern PAUSE = Pattern.compile(
            "(?:\\w: )?(Pause .*?)(?: \\d+M->.*)? ([\\d.]+)ms");
    private static final Pattern CPU = Pattern.compile(
            "User=([\\d.]+)s Sys=([\\d.]+)s.*");

    private final Instant from;
    private final Instant to;
    private final Map<String, Integer> causes = new TreeMap<>();
    private Instant first;
    private Instant last;
    private long allocated;
    private long after = -1;
    private double pauses;
    private double longest;
    private double cpu;

    private GcLogSummary(Instant from, Instant to) {
        this.from = from;
        this.to = to;
    }

    private void read(String text) {
        Matcher line = LINE.matcher(text);
        if (!line.matches()) return;
        Instant at = OffsetDateTime.parse(line.group(1), TIME).toInstant();
        if (at.isAfter(to)) return;
        String event = line.group(3);
        boolean counted = !at.isBefore(from);
        if (line.group(2).strip().equals("gc")) {
            readHeap(at, event, counted);
        }
        if (counted) {
            readPause(event);
        }
    }

    private void readHeap(Instant at, String event, boolean counted) {
        Matcher heap = HEAP.matcher(event);
        if (!heap.find()) return;
        if (counted && after >= 0) {
            allocated += Long.parseLong(heap.group(1)) - after;
            last = at;
        } else {
            first = at;
        }
        after = Long.parseLong(heap.group(2));
    }

    private void readPause(String event) {
        Matcher pause = PAUSE.matcher(event);
        Matcher times = CPU.matcher(event);
        if (pause.matches()) {
            double millis = Double.parseDouble(pause.group(2));
            pauses += millis;
            longest = Math.max(longest, millis);
            causes.merge(pause.group(1), 1, Integer::sum);
        } else if (times.matches()) {
            cpu += Double.parseDouble(times.group(1))
                    + Double.parseDouble(times.group(2));
        }
    }

    private void print() {
        double seconds = first == null || last == null ? 0
                : Duration.between(first, last).toMillis() / 1000.0;
        System.out.printf("allocation rate   %.0f MB/s%n",
                seconds == 0 ? 0 : allocated / seconds);
        System.out.printf("heap after GC     %d MB%n", after);
        System.out.printf("pauses            %d, %.1f ms in total, "
                + "longest %.1f ms%n",
                causes.values().stream().mapToInt(n -> n).sum(),
                pauses, longest);
        System.out.printf("CPU in pauses     %.2f s%n", cpu);
        causes.forEach((cause, count) ->
                System.out.printf("  %4d  %s%n", count, cause));
    }

    public static void main(String[] args) throws IOException {
        var summary = new GcLogSummary(
                args.length > 1 ? Instant.parse(args[1]) : Instant.MIN,
                args.length > 2 ? Instant.parse(args[2]) : Instant.MAX);
        try (var lines = Files.lines(Path.of(args[0]))) {
            lines.forEach(summary::read);
        }
        summary.print();
    }
}
