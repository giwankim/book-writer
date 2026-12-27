package waybill.service;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import waybill.courier.CourierLoader;
import waybill.domain.ParcelView;
import waybill.eta.EtaEstimator;
import waybill.index.TrackingIndex;
import waybill.label.LabelCache;
import waybill.manifest.HubLedger;
import waybill.manifest.ManifestExporter;
import waybill.page.PageRenderer;

/** The parts that make up one release of the service. */
public record Release(
        String version,
        HubLedger ledger,
        TrackingIndex index,
        EtaEstimator estimator,
        PageRenderer renderer,
        Consumer<String> onDelivered,
        Function<ParcelView, String> viewCounter,
        CourierLoader couriers,
        UnaryOperator<byte[]> archiver,
        ManifestExporter exporter,
        LabelCache labels) {}
