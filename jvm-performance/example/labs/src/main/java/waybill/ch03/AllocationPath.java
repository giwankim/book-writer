package waybill.ch03;

import java.time.Instant;
import waybill.domain.Scan;
import waybill.domain.ScanType;

public class AllocationPath {
    private static final int OBJECTS = 50_000_000;
    private static final int ROUNDS = 5;

    static Scan latest;

    public static void main(String[] args) {
        for (int round = 1; round <= ROUNDS; round++) {
            long start = System.nanoTime();
            allocate();
            long elapsed = System.nanoTime() - start;
            System.out.printf("round %d: %,6d ms, %5.1f ns per object%n",
                    round, elapsed / 1_000_000,
                    (double) elapsed / OBJECTS);
        }
    }

    private static void allocate() {
        Instant at = Instant.parse("2026-12-26T08:15:30Z");
        for (int i = 0; i < OBJECTS; i++) {
            latest = new Scan("BER-02", at, ScanType.ARRIVED);
        }
    }
}
