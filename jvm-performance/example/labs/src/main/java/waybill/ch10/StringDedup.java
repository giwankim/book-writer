package waybill.ch10;

import org.openjdk.jol.info.GraphLayout;
import waybill.index.NaiveIndex;
import waybill.sample.ParcelFeed;

/** Run with and without -XX:+UseStringDeduplication. */
public final class StringDedup {
    public static void main(String[] args) throws InterruptedException {
        var index = new NaiveIndex();
        ParcelFeed.fill(index);
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(1_000);
        }
        var graph = GraphLayout.parseInstance(index);
        System.out.printf("%.0f B/parcel%n%n",
                (double) graph.totalSize() / ParcelFeed.PARCELS);
        System.out.println(graph.toFootprint());
    }
}
