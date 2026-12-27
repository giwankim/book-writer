package waybill.ch06;

import java.util.List;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.ScanType;
import waybill.eta.EtaRange;
import waybill.page.ConcatPageRenderer;
import waybill.page.LeanPageRenderer;
import waybill.page.PageRenderer;
import waybill.sample.ParcelFeed;

public class TierWatch {
    private static final ParcelView PARCEL = new ParcelView(
            "WB000000123456", 1250,
            List.of(new Scan("BER-02", ParcelFeed.START,
                    ScanType.ACCEPTED)));
    private static final EtaRange ETA = new EtaRange(95, 140);

    static int pageLength(PageRenderer renderer) {
        return renderer.render(PARCEL, ETA).length();
    }

    static void serve(String name, PageRenderer renderer) {
        long start = System.nanoTime();
        long length = 0;
        for (int i = 0; i < 300_000; i++) {
            length += pageLength(renderer);
        }
        System.out.println("--- " + name + ": " + length + " characters, "
                + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    public static void main(String[] args) {
        var concat = new ConcatPageRenderer();
        serve("concat", concat);
        serve("concat", concat);
        var lean = new LeanPageRenderer();
        serve("lean", lean);
        serve("concat", concat);
    }
}
