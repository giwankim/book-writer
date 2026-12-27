package waybill.ch03;

import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import waybill.domain.ParcelView;
import waybill.domain.ScanMessage;
import waybill.domain.TrackingIds;
import waybill.eta.EtaRange;
import waybill.eta.LegHistory;
import waybill.sample.ParcelFeed;
import waybill.sample.SampleNetwork;
import waybill.service.Release;
import waybill.service.Releases;
import waybill.service.WaybillService;

public class BytesPerRequest {
    interface Request {
        Object answer(int n) throws IOException;
    }

    private static final ThreadMXBean THREADS = (ThreadMXBean)
            ManagementFactory.getThreadMXBean();

    static Object lastAnswer;

    public static void main(String[] args) throws IOException {
        Release release = Releases.of(args[0]);
        var service = new WaybillService(release);
        service.loadSample(ParcelFeed.PARCELS);
        System.out.println("release " + args[0] + ", bytes per request");

        report("page: find the parcel", 20_000,
                n -> release.index().find(id(n)));
        LegHistory leg = SampleNetwork.legHistories().get("BER-01").get(0);
        report("page: estimate the arrival", 20_000,
                n -> release.estimator().estimate(leg));
        ParcelView parcel = release.index().find(id(2));
        var eta = new EtaRange(480, 610);
        report("page: render the answer", 20_000,
                n -> release.renderer().render(parcel, eta));
        report("page, all of it", 20_000,
                n -> service.trackingPage(id(n)));
        String line = ParcelFeed.scanLines(2).getLast();
        report("scan", 20_000, n -> {
            service.accept(ScanMessage.parse(line));
            return null;
        });
        report("manifest", 200, n -> {
            service.exportManifest(
                    SampleNetwork.hub(n % SampleNetwork.MAIN_HUBS),
                    OutputStream.nullOutputStream());
            return null;
        });
    }

    private static void report(String what, int times, Request request)
            throws IOException {
        bytesEach(times, request);
        System.out.printf("%-28s %,12d%n", what,
                bytesEach(times, request));
    }

    private static long bytesEach(int times, Request request)
            throws IOException {
        long before = THREADS.getCurrentThreadAllocatedBytes();
        for (int n = 0; n < times; n++) {
            lastAnswer = request.answer(n);
        }
        return (THREADS.getCurrentThreadAllocatedBytes() - before) / times;
    }

    private static String id(int n) {
        return TrackingIds.format(ParcelFeed.FIRST_ID + n);
    }
}
