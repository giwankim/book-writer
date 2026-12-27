package waybill.ch09;

import java.util.Arrays;
import java.util.SplittableRandom;
import waybill.domain.ScanMessage;

public class TimelineFlame {
    static final int[] TRIPS = new SplittableRandom(9)
            .ints(1_000, 120, 6_000).toArray();
    static long result;

    static void sortTrips() {
        int[] copy = TRIPS.clone();
        Arrays.sort(copy);
        result += copy[500];
    }

    static void parseScan() {
        result += ScanMessage.parse(
                "WB000000123456,BER-02,2026-12-26T08:15:30Z,ACCEPTED,1250")
                .weightGrams();
    }

    static void repeat(int seconds, Runnable work) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end) {
            work.run();
        }
    }

    public static void main(String[] args) {
        repeat(4, TimelineFlame::sortTrips);
        repeat(4, TimelineFlame::parseScan);
        repeat(4, TimelineFlame::sortTrips);
        System.out.println(result);
    }
}
