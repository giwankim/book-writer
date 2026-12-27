package waybill.load;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import waybill.sample.ParcelFeed;

/** Command line of the load generators: --rate=1000 --duration=30 ... */
public record LoadOptions(String base, int rate, int warmup, int duration,
                          int connections, int thinkMillis, int labelRate,
                          int parcels) {

    public static final int DEFAULT_RATE = 1_000;

    public static LoadOptions parse(String[] args) {
        Map<String, String> given = Stream.of(args)
                .map(arg -> arg.replaceFirst("^--", "").split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
        Function<String, Integer> number =
                name -> Integer.valueOf(given.get(name));
        given.putIfAbsent("base", "http://localhost:8080");
        given.putIfAbsent("rate", "" + DEFAULT_RATE);
        given.putIfAbsent("warmup", "10");
        given.putIfAbsent("duration", "30");
        given.putIfAbsent("connections", "64");
        given.putIfAbsent("think", "0");
        given.putIfAbsent("labels", "0");
        given.putIfAbsent("parcels", "" + ParcelFeed.PARCELS);
        return new LoadOptions(given.get("base"), number.apply("rate"),
                number.apply("warmup"), number.apply("duration"),
                number.apply("connections"), number.apply("think"),
                number.apply("labels"), number.apply("parcels"));
    }
}
