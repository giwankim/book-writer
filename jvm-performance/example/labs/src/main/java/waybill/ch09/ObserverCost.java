package waybill.ch09;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.ScanType;
import waybill.eta.LegHistory;
import waybill.eta.ListEtaEstimator;
import waybill.page.ConcatPageRenderer;
import waybill.sample.SampleNetwork;

public class ObserverCost {
    static final int THREADS = 4;
    static final LongAdder pages = new LongAdder();
    static volatile boolean running = true;

    static void renderPages(List<LegHistory> legs, ParcelView parcel) {
        var estimator = new ListEtaEstimator();
        var renderer = new ConcatPageRenderer();
        long length = 0;
        for (int i = 0; running; i = (i + 1) % legs.size()) {
            var eta = estimator.estimate(legs.get(i));
            length += renderer.render(parcel, eta).length();
            pages.increment();
        }
        if (length == 0) {
            throw new IllegalStateException();
        }
    }

    static double pagesPerSecond(int seconds) throws InterruptedException {
        pages.reset();
        long start = System.nanoTime();
        Thread.sleep(seconds * 1_000L);
        return pages.sum() * 1e9 / (System.nanoTime() - start);
    }

    /** Arguments: a phase each, "off" or the name of a JFR setting. */
    public static void main(String[] args) throws Exception {
        var legs = SampleNetwork.legHistories().values().stream()
                .flatMap(List::stream).toList();
        var scans = new ArrayList<Scan>();
        for (int hour = 10; hour < 15; hour++) {
            scans.add(new Scan("BER-02", Instant.parse(
                    "2026-12-26T" + hour + ":15:30Z"), ScanType.ARRIVED));
        }
        var parcel = new ParcelView("WB000000123456", 1250, scans);
        for (int i = 0; i < THREADS; i++) {
            Thread.ofPlatform().start(() -> renderPages(legs, parcel));
        }
        Thread.sleep(5_000);
        if (args.length == 0) {
            System.out.printf("%,.0f pages/s%n", pagesPerSecond(20));
        }
        for (String phase : args) {
            if (phase.equals("off")) {
                print(phase, pagesPerSecond(4));
                continue;
            }
            var settings = Configuration.getConfiguration(phase);
            try (var recording = new Recording(settings)) {
                recording.start();
                print("JFR " + phase, pagesPerSecond(4));
            }
        }
        running = false;
    }

    static void print(String phase, double pages) {
        System.out.printf("%-12s %,7.0f pages/s%n", phase, pages);
    }
}
