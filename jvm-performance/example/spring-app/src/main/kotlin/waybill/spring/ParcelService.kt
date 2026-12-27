package waybill.spring

import org.springframework.stereotype.Service
import waybill.domain.ParcelView
import waybill.domain.ScanMessage
import waybill.domain.ScanType
import waybill.domain.TrackingIds
import waybill.eta.EtaEstimator
import waybill.eta.EtaRange
import waybill.index.DeliveredWindow
import waybill.index.TrackingIndex
import waybill.manifest.HubLedger
import waybill.page.PageRenderer
import waybill.sample.ParcelFeed
import waybill.sample.SampleNetwork

@Service
class ParcelService(
    private val index: TrackingIndex,
    private val ledger: HubLedger,
    private val deliveredWindow: DeliveredWindow?,
    private val estimator: EtaEstimator,
    private val renderer: PageRenderer,
    private val pageViews: PageViews,
    waybill: WaybillProperties,
) {
    private val legs = SampleNetwork.legHistories()

    init {
        ParcelFeed.send(waybill.parcels, ::accept)
    }

    fun accept(scan: ScanMessage) {
        if (scan.type == ScanType.ACCEPTED) {
            index.register(scan.trackingId, scan.weightGrams)
        }
        index.addScan(scan.trackingId, scan.hub, scan.at, scan.type)
        ledger.record(scan.trackingId, scan.hub, scan.at, scan.type)
        if (scan.type == ScanType.DELIVERED) {
            deliveredWindow?.delivered(scan.trackingId)
        }
    }

    /** Returns null when the parcel is unknown. */
    fun trackingPage(trackingId: String): String? {
        val parcel = index.find(trackingId) ?: return null
        pageViews.count(parcel)
        return renderer.render(parcel, eta(parcel))
    }

    private fun eta(parcel: ParcelView): EtaRange {
        val last = parcel.lastScan()
        if (last == null || last.type == ScanType.DELIVERED) {
            return EtaRange.UNKNOWN
        }
        val onward = legs.getValue(last.hub)
        val id = TrackingIds.parse(parcel.trackingId)
        return estimator.estimate(onward[(id % onward.size).toInt()])
    }
}
