package waybill.ch05;

import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.eta.EtaRange;
import waybill.index.NaiveIndex;
import waybill.page.ConcatPageRenderer;
import waybill.sample.ParcelFeed;

public class BusyIndex {
    private static final long PERIOD = TimeUnit.MILLISECONDS.toNanos(10);
    private static final int PAGES_PER_BATCH = 400;
    private static final EtaRange ETA = new EtaRange(480, 610);

    private final NaiveIndex index = new NaiveIndex();
    private final ConcatPageRenderer renderer = new ConcatPageRenderer();
    private final SplittableRandom random = new SplittableRandom(42);
    private final int[] inTransit =
            IntStream.range(0, ParcelFeed.PARCELS).toArray();
    private final int replacedPerBatch;
    private int next = ParcelFeed.PARCELS;

    BusyIndex(int replacedPerBatch) {
        this.replacedPerBatch = replacedPerBatch;
    }

    public static void main(String[] args) {
        int replaced = args.length > 0 ? Integer.parseInt(args[0]) : 200;
        int seconds = args.length > 1 ? Integer.parseInt(args[1]) : 20;
        var busy = new BusyIndex(replaced);
        ParcelFeed.fill(busy.index);
        System.out.println("loaded " + busy.index.size() + " parcels");
        long cpu = cpuOutsideMain();
        long slowest = busy.run(seconds * 100);
        System.out.printf("%d batches, one every 10 ms%n", seconds * 100);
        System.out.printf("slowest batch      %6.1f ms%n", slowest / 1e6);
        System.out.printf("CPU outside main   %6.2f s%n",
                (cpuOutsideMain() - cpu) / 1e9);
    }

    private long run(int batches) {
        long due = System.nanoTime();
        long slowest = 0;
        for (int batch = 0; batch < batches; batch++) {
            LockSupport.parkNanos(due - System.nanoTime());
            for (int i = 0; i < replacedPerBatch; i++) {
                replace(random.nextInt(inTransit.length));
            }
            for (int i = 0; i < PAGES_PER_BATCH; i++) {
                int parcel = inTransit[random.nextInt(inTransit.length)];
                renderer.render(index.find(id(parcel)), ETA);
            }
            slowest = Math.max(slowest, System.nanoTime() - due);
            due += PERIOD;
        }
        return slowest;
    }

    private void replace(int slot) {
        index.remove(id(inTransit[slot]));
        inTransit[slot] = next;
        for (String line : ParcelFeed.scanLines(next++)) {
            ScanMessage scan = ScanMessage.parse(line);
            if (scan.type() == ScanType.ACCEPTED) {
                index.register(scan.trackingId(), scan.weightGrams());
            }
            index.addScan(scan.trackingId(), scan.hub(), scan.at(),
                    scan.type());
        }
    }

    private static String id(int parcel) {
        return TrackingIds.format(ParcelFeed.FIRST_ID + parcel);
    }

    private static long cpuOutsideMain() {
        var process = (OperatingSystemMXBean)
                ManagementFactory.getOperatingSystemMXBean();
        return process.getProcessCpuTime() - ManagementFactory
                .getThreadMXBean().getCurrentThreadCpuTime();
    }
}
