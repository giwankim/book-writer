package waybill.load;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.regex.Pattern;

/** What a dashboard would show: for args[1] s, every args[2] s. */
public final class ActuatorPoll {
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final double MB = 1_048_576;

    private final String base;

    private ActuatorPoll(String base) {
        this.base = base + "/actuator/metrics/";
    }

    private String json(String meter) throws InterruptedException {
        var uri = URI.create(base + meter);
        try {
            return CLIENT.send(HttpRequest.newBuilder(uri).build(),
                    BodyHandlers.ofString()).body();
        } catch (IOException e) {
            return "";
        }
    }

    /** 0 when there is no such meter yet. */
    private double value(String meter, String statistic)
            throws InterruptedException {
        var matcher = Pattern.compile("\"statistic\":\"" + statistic
                + "\",\"value\":([-0-9.E]+)").matcher(json(meter));
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0;
    }

    private void row(int second) throws InterruptedException {
        System.out.printf("%4d %9.0f %10.1f %8.0f %8.2f %7.0f%n", second,
                value("jvm.memory.used?tag=area:heap", "VALUE") / MB,
                value("jvm.buffer.memory.used?tag=id:direct", "VALUE") / MB,
                value("jvm.gc.pause", "COUNT"),
                value("jvm.gc.pause", "TOTAL_TIME"),
                value("http.server.requests?tag=outcome:SERVER_ERROR",
                        "COUNT"));
    }

    public static void main(String[] args) throws InterruptedException {
        var poll = new ActuatorPoll(args[0]);
        while (poll.json("jvm.gc.pause").isEmpty()) {
            Thread.sleep(200);
        }
        System.out.println(
                "   s   heap MB  direct MB   pauses   s in GC    5xx");
        long start = System.nanoTime();
        int seconds = Integer.parseInt(args[1]);
        int step = Integer.parseInt(args[2]);
        for (int second = 0; second <= seconds; second += step) {
            long due = start + second * 1_000_000_000L;
            Thread.sleep(Math.max(0, (due - System.nanoTime()) / 1_000_000));
            poll.row(second);
        }
        System.out.println();
        System.out.println(poll.json("jvm.gc.pause"));
    }
}
