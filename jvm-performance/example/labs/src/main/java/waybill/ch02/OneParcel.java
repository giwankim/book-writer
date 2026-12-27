package waybill.ch02;

import java.util.function.Consumer;
import org.openjdk.jol.info.GraphLayout;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.index.NaiveIndex;
import waybill.index.TrackingIndex;
import waybill.sample.ParcelFeed;

public class OneParcel {
    private static final int WITH_FIVE_SCANS = 2;
    private static final int DATA_BYTES = 8 + 4 + 5 * 8;

    public static void main(String[] args) {
        var one = new NaiveIndex();
        Consumer<ScanMessage> receiver = into(one);
        for (String line : ParcelFeed.scanLines(WITH_FIVE_SCANS)) {
            System.out.println(line);
            receiver.accept(ScanMessage.parse(line));
        }
        System.out.println(GraphLayout.parseInstance(one).toFootprint());

        var all = new NaiveIndex();
        ParcelFeed.fill(all);
        GraphLayout graph = GraphLayout.parseInstance(all);
        System.out.println(graph.toFootprint());
        long perParcel = graph.totalSize() / all.size();
        System.out.printf("%,d parcels: %.1f MB, %d B each, %.1f %% data%n",
                all.size(), graph.totalSize() / 1048576.0, perParcel,
                100.0 * DATA_BYTES / perParcel);
    }

    private static Consumer<ScanMessage> into(TrackingIndex index) {
        return scan -> {
            if (scan.type() == ScanType.ACCEPTED) {
                index.register(scan.trackingId(), scan.weightGrams());
            }
            index.addScan(scan.trackingId(), scan.hub(), scan.at(),
                    scan.type());
        };
    }
}
