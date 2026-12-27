package waybill.spring

import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component
import waybill.domain.ParcelView

@Component
class PageViews(
    private val meters: MeterRegistry,
    waybill: WaybillProperties,
) {
    private val byHub = waybill.since("1.3")

    fun count(parcel: ParcelView) {
        val (tag, value) =
            if (byHub) "hub" to (parcel.lastScan()?.hub ?: "none")
            else "parcel" to parcel.trackingId
        meters.counter("page.views", tag, value).increment()
    }
}
