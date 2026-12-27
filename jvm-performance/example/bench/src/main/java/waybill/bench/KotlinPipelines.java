package waybill.bench;

import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import waybill.kt.Pipelines;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class KotlinPipelines {
    @Param({"5", "1000", "100000"})
    private int n;
    private List<Integer> minutes;
    int[] arr; List<String> names;

    private int[] array;

    @Setup
    public void fill() {
        array = new SplittableRandom(n).ints(n, 200, 6_000).toArray();
        minutes = IntStream.of(array).boxed().toList();
    }

    @Benchmark
    public int sumList() {
        return Pipelines.listSum(minutes);
    }

    @Benchmark
    public int sumSequence() {
        return Pipelines.sequenceSum(minutes);
    }

    @Benchmark
    public int sumLoop() {
        return Pipelines.loopSum(minutes);
    }

    @Benchmark
    public List<Integer> sortedList() {
        return Pipelines.listSorted(minutes);
    }

    @Benchmark
    public List<Integer> sortedSequence() {
        return Pipelines.sequenceSorted(minutes);
    }

    @Benchmark
    public int[] sortedLoop() {
        return Pipelines.loopSorted(minutes);
    }

    @Benchmark
    public int arrayList() {
        return Pipelines.listSum(array);
    }

    @Benchmark
    public int arraySequence() {
        return Pipelines.sequenceSum(array);
    }

    @Benchmark
    public int arraySumOf() {
        return Pipelines.sumOf(array);
    }
}
