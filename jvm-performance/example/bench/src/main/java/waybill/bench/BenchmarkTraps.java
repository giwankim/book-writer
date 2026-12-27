package waybill.bench;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.ScanType;
import waybill.eta.EtaRange;
import waybill.page.ConcatPageRenderer;
import waybill.sample.ParcelFeed;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
public class BenchmarkTraps {
    private static final long SAME_ID = 123_456;

    double lat = 52.5, lon = 13.4, toLat = 48.1, toLon = 11.6;
    long id = 123_456;
    ConcatPageRenderer renderer = new ConcatPageRenderer();
    EtaRange eta = new EtaRange(95, 140);
    ParcelView parcel = new ParcelView("WB000000123456", 1250,
            List.of(new Scan("BER-02", ParcelFeed.START,
                    ScanType.ACCEPTED)));

    static double kilometers(double lat, double lon,
                             double toLat, double toLon) {
        double north = Math.toRadians(toLat - lat);
        double east = Math.toRadians(toLon - lon)
                * Math.cos(Math.toRadians((lat + toLat) / 2));
        return 6371 * Math.sqrt(north * north + east * east);
    }

    static int checkDigit(long id) {
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = (int) (id % 10);
            sum += i % 2 == 0 ? 3 * digit : digit;
            id /= 10;
        }
        return (10 - sum % 10) % 10;
    }

    @Benchmark
    public void empty() {
    }

    @Benchmark
    public void distanceDropped() {
        kilometers(lat, lon, toLat, toLon);
    }

    @Benchmark
    public double distanceReturned() {
        return kilometers(lat, lon, toLat, toLon);
    }

    @Benchmark
    public void digitDropped() {
        checkDigit(id);
    }

    @Benchmark
    public int digitReturned() {
        return checkDigit(id);
    }

    @Benchmark
    public int digitConstant() {
        return checkDigit(SAME_ID);
    }

    @Benchmark
    public String page() {
        return renderer.render(parcel, eta);
    }
}
