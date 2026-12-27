package waybill.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import waybill.courier.CourierAdapter;
import waybill.domain.ParcelView;
import waybill.domain.Scan;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.eta.EtaRange;
import waybill.eta.LegHistory;
import waybill.metrics.Counters;
import waybill.sample.ParcelFeed;
import waybill.sample.SampleNetwork;

public final class WaybillService {
    private final Release release;
    private final Map<String, List<LegHistory>> legs =
            SampleNetwork.legHistories();
    private final Counters counters = new Counters();
    private volatile CourierAdapter courier;

    public WaybillService(Release release) {
        this.release = release;
    }

    public void loadSample(int parcels) {
        ParcelFeed.send(parcels, this::accept);
    }

    public void accept(ScanMessage scan) {
        if (scan.type() == ScanType.ACCEPTED) {
            release.index().register(scan.trackingId(), scan.weightGrams());
        }
        release.index().addScan(
                scan.trackingId(), scan.hub(), scan.at(), scan.type());
        release.ledger().record(
                scan.trackingId(), scan.hub(), scan.at(), scan.type());
        if (scan.type() == ScanType.DELIVERED) {
            release.onDelivered().accept(scan.trackingId());
        }
    }

    /** Returns null when the parcel is unknown. */
    public String trackingPage(String trackingId) {
        ParcelView parcel = release.index().find(trackingId);
        if (parcel == null) {
            return null;
        }
        counters.increment(release.viewCounter().apply(parcel));
        return release.renderer().render(parcel, eta(parcel));
    }

    private EtaRange eta(ParcelView parcel) {
        Scan last = parcel.lastScan();
        if (last == null || last.type() == ScanType.DELIVERED) {
            return EtaRange.UNKNOWN;
        }
        List<LegHistory> onward = legs.get(last.hub());
        long id = TrackingIds.parse(parcel.trackingId());
        LegHistory leg = onward.get((int) (id % onward.size()));
        return release.estimator().estimate(leg);
    }

    public boolean hasManifest(String hub) {
        return release.ledger().rowCount(hub) > 0;
    }

    public void exportManifest(String hub, OutputStream out)
            throws IOException {
        release.exporter().export(hub, out);
    }

    /** Compresses a manifest in blocks, for the archive. */
    public void archiveManifest(String hub, OutputStream archive)
            throws IOException {
        try (var blocks = new BlockOutputStream(
                block -> archive.write(release.archiver().apply(block)))) {
            exportManifest(hub, blocks);
        }
    }

    public boolean hasLabels() {
        return release.labels() != null;
    }

    public ByteBuffer label(String trackingId) {
        return release.labels().label(trackingId);
    }

    public synchronized void installCourier(Path jar) {
        CourierAdapter previous = courier;
        courier = release.couriers().load(jar);
        if (previous != null) {
            release.couriers().unload(previous);
        }
    }

    public Optional<String> courierLink(String trackingId) {
        return Optional.ofNullable(courier)
                .map(adapter -> adapter.trackingUrl(trackingId));
    }

    public Counters counters() {
        return counters;
    }

    public int parcels() {
        return release.index().size();
    }
}
