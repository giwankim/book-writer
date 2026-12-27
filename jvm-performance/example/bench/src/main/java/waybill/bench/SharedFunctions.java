package waybill.bench;

import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import waybill.kt.Conveniences;
import waybill.kt.OtherCallers;
import waybill.kt.Pipelines;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class SharedFunctions {
    @Param({"false", "true"})
    private boolean othersToo;
    private final int[] array = new SplittableRandom(1)
            .ints(100, 200, 6_000).toArray();
    private final List<Integer> minutes =
            IntStream.of(array).boxed().toList();
    private final Conveniences kotlin = new Conveniences(array);
    private int limit = 480;
    private long matches;

    @Setup
    public void callFromElsewhere() {
        var others = new OtherCallers(array);
        for (int i = 0; othersToo && i < 20_000; i++) {
            matches += others.run();
        }
    }

    @Benchmark
    public int lambda() {
        return kotlin.capturing(limit);
    }

    @Benchmark
    public int lambdaInlined() {
        return kotlin.inlined(limit);
    }

    @Benchmark
    public int sequence() {
        return Pipelines.sequenceSum(minutes);
    }

    @Benchmark
    public int list() {
        return Pipelines.listSum(minutes);
    }
}
