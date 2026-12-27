package waybill.ch04;

import java.util.SplittableRandom;
import waybill.domain.ParcelView;
import waybill.domain.TrackingIds;
import waybill.eta.EtaRange;
import waybill.index.NaiveIndex;
import waybill.page.ConcatPageRenderer;
import waybill.sample.ParcelFeed;

public class SerialCycle {
    private static final int PAGES = 200_000;
    private static final int SLOW_CLIENTS = 2_000;

    public static void main(String[] args) {
        var index = new NaiveIndex();
        ParcelFeed.fill(index);
        System.out.println("--- " + index.size() + " parcels loaded");

        var renderer = new ConcatPageRenderer();
        var eta = new EtaRange(480, 610);
        var random = new SplittableRandom(42);
        var beingSent = new String[SLOW_CLIENTS];
        for (int n = 0; n < PAGES; n++) {
            ParcelView parcel = index.find(
                    TrackingIds.format(ParcelFeed.FIRST_ID + n));
            beingSent[random.nextInt(SLOW_CLIENTS)] =
                    renderer.render(parcel, eta);
        }
        System.out.println("--- " + PAGES + " pages rendered, "
                + beingSent.length + " still being sent");
        System.gc();
        System.out.println("--- " + index.size() + " parcels still here");
    }
}
