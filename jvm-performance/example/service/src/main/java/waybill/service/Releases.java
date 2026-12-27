package waybill.service;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import waybill.courier.ClosingCourierLoader;
import waybill.courier.CourierLoader;
import waybill.domain.ParcelView;
import waybill.eta.EtaEstimator;
import waybill.eta.LeanEtaEstimator;
import waybill.eta.ListEtaEstimator;
import waybill.index.CompactIndex;
import waybill.index.DeliveredWindow;
import waybill.index.NaiveIndex;
import waybill.index.TrackingIndex;
import waybill.label.LabelCache;
import waybill.label.SoftDirectLabelCache;
import waybill.label.WeighedLabelCache;
import waybill.manifest.BufferedManifestExporter;
import waybill.manifest.ClosingManifestArchiver;
import waybill.manifest.HubLedger;
import waybill.manifest.ManifestArchiver;
import waybill.manifest.ManifestExporter;
import waybill.manifest.StreamingManifestExporter;
import waybill.page.ConcatPageRenderer;
import waybill.page.LeanPageRenderer;
import waybill.page.PageRenderer;
import waybill.sample.ParcelFeed;

public final class Releases {
    public static final List<String> VERSIONS = List.of(
            "1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7");
    private static final int DELIVERED_TO_KEEP = 10_000;
    private static final long LABEL_BYTES_TO_KEEP = 16L * 1024 * 1024;
    private static final String PLUGIN = "waybill.plugin.";

    private final int current;

    private Releases(String version) {
        current = VERSIONS.indexOf(version);
        if (current < 0) {
            throw new IllegalArgumentException(
                    "unknown release " + version);
        }
    }

    public static Release of(String version) {
        return new Releases(version).assemble();
    }

    private Release assemble() {
        var ledger = new HubLedger(ParcelFeed.START);
        TrackingIndex index = since("1.1")
                ? new CompactIndex() : new NaiveIndex();
        EtaEstimator estimator = since("1.2")
                ? new LeanEtaEstimator() : new ListEtaEstimator();
        PageRenderer renderer = since("1.2")
                ? new LeanPageRenderer() : new ConcatPageRenderer();
        Consumer<String> onDelivered = since("1.3")
                ? new DeliveredWindow(index, DELIVERED_TO_KEEP)::delivered
                : trackingId -> {};
        Function<ParcelView, String> viewCounter = since("1.3")
                ? Releases::viewsByHub : Releases::viewsByParcel;
        CourierLoader couriers = since("1.4")
                ? new ClosingCourierLoader(PLUGIN + "TidyRoadrunnerAdapter")
                : new CourierLoader(PLUGIN + "RoadrunnerAdapter");
        UnaryOperator<byte[]> archiver = since("1.4")
                ? new ClosingManifestArchiver()::compress
                : new ManifestArchiver()::compress;
        ManifestExporter exporter = since("1.5")
                ? new StreamingManifestExporter(ledger)
                : new BufferedManifestExporter(ledger);
        return new Release(VERSIONS.get(current), ledger, index, estimator,
                renderer, onDelivered, viewCounter, couriers, archiver,
                exporter, labels());
    }

    private LabelCache labels() {
        if (since("1.7")) {
            return new WeighedLabelCache(LABEL_BYTES_TO_KEEP);
        }
        return since("1.6") ? new SoftDirectLabelCache() : null;
    }

    private boolean since(String version) {
        return current >= VERSIONS.indexOf(version);
    }

    static String viewsByParcel(ParcelView parcel) {
        return "page.views{parcel=" + parcel.trackingId() + "}";
    }

    static String viewsByHub(ParcelView parcel) {
        var last = parcel.lastScan();
        return "page.views{hub=" + (last == null ? "" : last.hub()) + "}";
    }
}
