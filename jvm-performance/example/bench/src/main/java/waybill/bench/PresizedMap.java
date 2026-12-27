package waybill.bench;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import waybill.domain.TrackingIds;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class PresizedMap {
    private final String[] ids = IntStream.range(0, 1_000)
            .mapToObj(TrackingIds::format).toArray(String[]::new);

    @Benchmark
    public Map<String, String> defaultSize() {
        return fill(new HashMap<>());
    }

    @Benchmark
    public Map<String, String> constructor() {
        return fill(new HashMap<>(ids.length));
    }

    @Benchmark
    public Map<String, String> newHashMap() {
        return fill(HashMap.newHashMap(ids.length));
    }

    private Map<String, String> fill(Map<String, String> map) {
        for (String id : ids) {
            map.put(id, id);
        }
        return map;
    }
}
