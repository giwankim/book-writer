package waybill.bench;

import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import waybill.kt.Conveniences;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class KotlinLambdas {
    private final Conveniences kotlin = new Conveniences(
            new SplittableRandom(1).ints(100, 200, 6_000).toArray());
    private int limit = 480;

    @Benchmark
    public int inlined() {
        return kotlin.inlined(limit);
    }

    @Benchmark
    public int nonCapturing() {
        return kotlin.nonCapturing();
    }

    @Benchmark
    public int capturing() {
        return kotlin.capturing(limit);
    }

    @Benchmark
    public void nonCapturingKept() {
        kotlin.keepNonCapturing();
    }

    @Benchmark
    public void capturingKept() {
        kotlin.keepCapturing(limit);
    }

    @Benchmark
    public int spread() {
        return kotlin.spread();
    }

    @Benchmark
    public int passArray() {
        return kotlin.passArray();
    }

    @Benchmark
    public int nullableInt() {
        return kotlin.nullableInt(limit);
    }
}
