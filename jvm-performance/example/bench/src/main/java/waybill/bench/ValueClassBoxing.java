package waybill.bench;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import waybill.kt.IdFields;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class ValueClassBoxing {
    private final IdFields fields = new IdFields();
    private long raw = 123_456;
    private String text = "roadrunner";

    @Benchmark
    public void plain() {
        fields.storePlain(raw++);
    }

    @Benchmark
    public void nullable() {
        fields.storeNullable(raw++);
    }

    @Benchmark
    public void inList() {
        fields.storeInList(raw++);
    }

    @Benchmark
    public void asInterface() {
        fields.storeAsInterface(raw++);
    }

    @Benchmark
    public void dataClass() {
        fields.storeDataClass(raw++);
    }

    @Benchmark
    public void nullableText() {
        fields.storeNullableText(text);
    }

    @Benchmark
    public long passedToGeneric() {
        return fields.passToGeneric(raw++);
    }
}
