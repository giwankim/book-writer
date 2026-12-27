package waybill.spring

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import waybill.courier.ClosingCourierLoader
import waybill.courier.CourierLoader
import waybill.eta.EtaEstimator
import waybill.eta.LeanEtaEstimator
import waybill.eta.ListEtaEstimator
import waybill.index.CompactIndex
import waybill.index.DeliveredWindow
import waybill.index.NaiveIndex
import waybill.index.TrackingIndex
import waybill.label.LabelCache
import waybill.label.SoftDirectLabelCache
import waybill.label.WeighedLabelCache
import waybill.manifest.BufferedManifestExporter
import waybill.manifest.HubLedger
import waybill.manifest.ManifestExporter
import waybill.manifest.StreamingManifestExporter
import waybill.page.ConcatPageRenderer
import waybill.page.LeanPageRenderer
import waybill.page.PageRenderer
import waybill.sample.ParcelFeed

/** Picks the parts of one release, as Releases does in `service`. */
@Configuration
class WaybillConfiguration(private val waybill: WaybillProperties) {
    @Bean
    fun ledger() = HubLedger(ParcelFeed.START)

    @Bean
    fun index(): TrackingIndex =
        if (waybill.since("1.1")) CompactIndex() else NaiveIndex()

    @Bean
    fun estimator(): EtaEstimator =
        if (waybill.since("1.2")) LeanEtaEstimator()
        else ListEtaEstimator()

    @Bean
    fun renderer(): PageRenderer =
        if (waybill.since("1.2")) LeanPageRenderer()
        else ConcatPageRenderer()

    @Bean
    fun deliveredWindow(index: TrackingIndex): DeliveredWindow? =
        if (waybill.since("1.3")) DeliveredWindow(index, DELIVERED_TO_KEEP)
        else null

    @Bean
    fun courierLoader(): CourierLoader =
        if (waybill.since("1.4")) {
            ClosingCourierLoader("waybill.plugin.TidyRoadrunnerAdapter")
        } else {
            CourierLoader("waybill.plugin.RoadrunnerAdapter")
        }

    @Bean
    fun exporter(ledger: HubLedger): ManifestExporter =
        if (waybill.since("1.5")) StreamingManifestExporter(ledger)
        else BufferedManifestExporter(ledger)

    @Bean
    fun labels(): LabelCache? = when {
        waybill.since("1.7") -> WeighedLabelCache(LABEL_BYTES_TO_KEEP)
        waybill.since("1.6") -> SoftDirectLabelCache()
        else -> null
    }

    private companion object {
        const val DELIVERED_TO_KEEP = 10_000
        const val LABEL_BYTES_TO_KEEP = 16L * 1024 * 1024
    }
}
