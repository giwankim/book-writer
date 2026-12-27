package waybill.ch10;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.openjdk.jol.info.GraphLayout;
import waybill.domain.Scan;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.index.CompactIndex;
import waybill.index.HubCodes;
import waybill.index.NaiveIndex;
import waybill.index.TrackingIndex;
import waybill.sample.ParcelFeed;

/** The same 200,000 parcels in seven representations. */
public final class IndexFootprint {
    private static final int DATA_BYTES = 52;
    private static double previous;

    interface Parcel {
        void add(Scan scan, HubCodes hubs);
    }

    static final class ObjectParcel implements Parcel {
        private final String trackingId;
        private final Integer weightGrams;
        private final List<Scan> scans;
        private Map<String, String> notes;

        ObjectParcel(ScanMessage first, List<Scan> scans) {
            this.trackingId = first.trackingId();
            this.weightGrams = first.weightGrams();
            this.scans = scans;
        }

        @Override
        public void add(Scan scan, HubCodes hubs) {
            scans.add(scan);
        }
    }

    record FlatScan(String hub, long epochSecond, ScanType type) {}

    static final class FlatParcel implements Parcel {
        private final String trackingId;
        private final int weightGrams;
        private final List<FlatScan> scans = new ArrayList<>(4);
        private Map<String, String> notes;

        FlatParcel(ScanMessage first) {
            this.trackingId = first.trackingId();
            this.weightGrams = first.weightGrams();
        }

        @Override
        public void add(Scan scan, HubCodes hubs) {
            scans.add(new FlatScan(scan.hub(),
                    scan.at().getEpochSecond(), scan.type()));
        }
    }

    static final class PackedParcel implements Parcel {
        private final String trackingId;
        private final int weightGrams;
        private int scanCount;
        private long[] scans = new long[4];
        private Map<String, String> notes;

        PackedParcel(ScanMessage first) {
            this.trackingId = first.trackingId();
            this.weightGrams = first.weightGrams();
        }

        @Override
        public void add(Scan scan, HubCodes hubs) {
            if (scanCount == scans.length) {
                scans = Arrays.copyOf(scans, scanCount * 2);
            }
            scans[scanCount++] = scan.at().getEpochSecond() << 24
                    | (long) hubs.idOf(scan.hub()) << 8
                    | scan.type().ordinal();
        }
    }

    public static void main(String[] args) {
        System.out.printf("%-28s %8s %6s %7s %8s %5s%n", "",
                "B/parcel", "saved", "MB", "objects", "data");
        row("NaiveIndex", fill(new NaiveIndex()));
        row("1 share the hub strings", fillSharingHubs());
        row("2 no empty notes map", fill(first ->
                new ObjectParcel(first, new ArrayList<>())));
        row("3 list for 4 scans, not 10", fill(first ->
                new ObjectParcel(first, new ArrayList<>(4))));
        row("4 no Instant, no Integer", fill(FlatParcel::new));
        row("5 a scan is one long", fill(PackedParcel::new));
        row("6 long keys: CompactIndex", fill(new CompactIndex()));
    }

    private static Object fill(TrackingIndex index) {
        ParcelFeed.fill(index);
        return index;
    }

    private static Object fillSharingHubs() {
        var index = new NaiveIndex();
        var hubs = new HubCodes();
        ParcelFeed.send(ParcelFeed.PARCELS, scan -> {
            if (scan.type() == ScanType.ACCEPTED) {
                index.register(scan.trackingId(), scan.weightGrams());
            }
            index.addScan(scan.trackingId(), shared(hubs, scan.hub()),
                    scan.at(), scan.type());
        });
        return index;
    }

    private static Object fill(Function<ScanMessage, Parcel> register) {
        var parcels = new ConcurrentHashMap<String, Parcel>();
        var hubs = new HubCodes();
        ParcelFeed.send(ParcelFeed.PARCELS, scan -> {
            if (scan.type() == ScanType.ACCEPTED) {
                parcels.put(scan.trackingId(), register.apply(scan));
            }
            parcels.get(scan.trackingId()).add(new Scan(
                    shared(hubs, scan.hub()), scan.at(), scan.type()), hubs);
        });
        return List.of(parcels, hubs);
    }

    private static String shared(HubCodes hubs, String hub) {
        return hubs.codeOf(hubs.idOf(hub));
    }

    private static void row(String name, Object index) {
        var graph = GraphLayout.parseInstance(index);
        double each = (double) graph.totalSize() / ParcelFeed.PARCELS;
        System.out.printf("%-28s %8.0f %6s %7.1f %8.1f %4.0f%%%n",
                name, each,
                previous == 0 ? "" : "%.0f".formatted(previous - each),
                graph.totalSize() / 1048576.0,
                (double) graph.totalCount() / ParcelFeed.PARCELS,
                100 * DATA_BYTES / each);
        previous = each;
    }
}
