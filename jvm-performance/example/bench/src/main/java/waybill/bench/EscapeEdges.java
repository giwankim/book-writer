package waybill.bench;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class EscapeEdges {
    record Trip(int minutes, int stops) {}

    int minutes = 95;
    int stops = 3;
    boolean express;

    @Benchmark
    public int localObject() {
        var trip = new Trip(minutes, stops);
        return trip.minutes() + trip.stops();
    }

    @Benchmark
    public int mergedObject() {
        express = !express;
        Trip trip;
        if (express) {
            trip = new Trip(minutes, 0);
        } else {
            trip = new Trip(minutes, stops);
        }
        return trip.minutes() + trip.stops();
    }

    @Benchmark
    public int array64() {
        int[] hours = new int[64];
        hours[7] = minutes;
        return hours[7] + hours.length;
    }

    @Benchmark
    public int array65() {
        int[] hours = new int[65];
        hours[7] = minutes;
        return hours[7] + hours.length;
    }
}
