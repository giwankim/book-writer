package waybill.sample;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Consumer;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.index.TrackingIndex;

/** The parcels in transit: 200,000 of them, five scans on average. */
public final class ParcelFeed {
    public static final int PARCELS = 200_000;
    public static final long FIRST_ID = 100_000;
    public static final Instant START =
            Instant.parse("2026-12-21T00:00:00Z");

    private ParcelFeed() {}

    /** The nth parcel's scans, oldest first, as a scanner sends them. */
    public static List<String> scanLines(int n) {
        String trackingId = TrackingIds.format(FIRST_ID + n);
        var random = new SplittableRandom(n);
        int weight = random.nextInt(200, 20_000);
        int hub = random.nextInt(5) < 2
                ? random.nextInt(SampleNetwork.MAIN_HUBS)
                : random.nextInt(SampleNetwork.HUBS);
        Instant at = START.plusSeconds(random.nextInt(2 * 86_400));
        int scans = 3 + n % 5;
        var lines = new ArrayList<String>(scans);
        for (int i = 0; i < scans; i++) {
            ScanType type = i == 0 ? ScanType.ACCEPTED
                    : i % 2 == 1 ? ScanType.DEPARTED : ScanType.ARRIVED;
            if (type == ScanType.ARRIVED) {
                hub = SampleNetwork.nextHub(
                        hub, random.nextInt(SampleNetwork.LEGS_PER_HUB));
            }
            lines.add(new ScanMessage(trackingId, SampleNetwork.hub(hub),
                    at, type, weight).toLine());
            at = at.plusSeconds(random.nextInt(1_800, 28_800));
        }
        return lines;
    }

    public static void send(int parcels, Consumer<ScanMessage> receiver) {
        for (int n = 0; n < parcels; n++) {
            for (String line : scanLines(n)) {
                receiver.accept(ScanMessage.parse(line));
            }
        }
    }

    public static void fill(TrackingIndex index) {
        send(PARCELS, scan -> {
            if (scan.type() == ScanType.ACCEPTED) {
                index.register(scan.trackingId(), scan.weightGrams());
            }
            index.addScan(scan.trackingId(), scan.hub(), scan.at(),
                    scan.type());
        });
    }
}
