package waybill.ch04;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.index.NaiveIndex;
import waybill.index.TrackingIndex;
import waybill.sample.ParcelFeed;

public class HeapSizeSweep {
    private static final int WARM_UP = 200_000;
    private static final int REPLACED = 500_000;

    public static void main(String[] args) {
        var index = new NaiveIndex();
        ParcelFeed.fill(index);
        replace(index, ParcelFeed.PARCELS, WARM_UP);

        long collections = collections();
        long gcCpu = cpuOutsideMain();
        long start = System.nanoTime();
        replace(index, ParcelFeed.PARCELS + WARM_UP, REPLACED);
        long elapsed = System.nanoTime() - start;
        System.out.printf(
                "collections %4d   GC CPU %6.2f s   elapsed %5.1f s%n",
                collections() - collections,
                (cpuOutsideMain() - gcCpu) / 1e9, elapsed / 1e9);
    }

    private static void replace(TrackingIndex index, int from, int count) {
        for (int n = from; n < from + count; n++) {
            for (String line : ParcelFeed.scanLines(n)) {
                ScanMessage scan = ScanMessage.parse(line);
                if (scan.type() == ScanType.ACCEPTED) {
                    index.register(scan.trackingId(), scan.weightGrams());
                }
                index.addScan(scan.trackingId(), scan.hub(), scan.at(),
                        scan.type());
            }
            index.remove(TrackingIds.format(
                    ParcelFeed.FIRST_ID + n - ParcelFeed.PARCELS));
        }
    }

    private static long collections() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .sum();
    }

    private static long cpuOutsideMain() {
        var process = (OperatingSystemMXBean)
                ManagementFactory.getOperatingSystemMXBean();
        return process.getProcessCpuTime() - ManagementFactory
                .getThreadMXBean().getCurrentThreadCpuTime();
    }
}
