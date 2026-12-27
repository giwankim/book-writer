package waybill.ch12;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.time.Instant;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.metrics.Counters;
import waybill.sample.SampleNetwork;
import waybill.service.Release;
import waybill.service.Releases;

public final class DayReplay {
    private static final int DAYS = 10;
    private static final int PARCELS_PER_DAY = 50_000;
    private static final int SECONDS_PER_DAY = 86_400;
    private static final Instant START =
            Instant.parse("2026-12-21T00:00:00Z");

    private final Release parcels;
    private final Release metrics;
    private final Counters counters = new Counters();

    private DayReplay(String parcels, String metrics) {
        this.parcels = Releases.of(parcels);
        this.metrics = Releases.of(metrics);
    }

    private void parcel(int day, int n) {
        String id = TrackingIds.format(day * 1_000_000L + n);
        Instant at = START.plusSeconds(day * (long) SECONDS_PER_DAY + n);
        parcels.index().register(id, 1_000);
        for (ScanType type : ScanType.values()) {
            String hub = SampleNetwork.hub(
                    (n + type.ordinal()) % SampleNetwork.HUBS);
            parcels.index().addScan(id, hub, at, type);
            at = at.plusSeconds(3_600);
        }
        var view = parcels.index().find(id);
        counters.increment(metrics.viewCounter().apply(view));
        parcels.onDelivered().accept(id);
    }

    public static void main(String[] args) throws InterruptedException {
        var replay = new DayReplay(args[0], args[1]);
        System.out.println(
                "day  live MB  old pool MB  parcels  counters");
        for (int day = 1; day <= DAYS; day++) {
            for (int n = 0; n < PARCELS_PER_DAY; n++) {
                replay.parcel(day, n);
            }
            System.gc();
            System.out.printf("%3d %8.1f %12.1f %8d %9d%n", day,
                    megabytes(ManagementFactory.getMemoryMXBean()
                            .getHeapMemoryUsage().getUsed()),
                    megabytes(oldPool().getCollectionUsage().getUsed()),
                    replay.parcels.index().size(), replay.counters.size());
            Thread.sleep(2_000);
        }
    }

    private static MemoryPoolMXBean oldPool() {
        return ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getName().contains("Old Gen"))
                .findFirst().orElseThrow();
    }

    private static double megabytes(long bytes) {
        return bytes / 1_048_576.0;
    }
}
