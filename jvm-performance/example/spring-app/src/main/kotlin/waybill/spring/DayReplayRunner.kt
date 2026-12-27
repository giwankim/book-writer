package waybill.spring

import java.lang.management.ManagementFactory
import java.time.Duration
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component
import waybill.domain.ScanType
import waybill.domain.TrackingIds
import waybill.index.DeliveredWindow
import waybill.index.TrackingIndex
import waybill.sample.ParcelFeed
import waybill.sample.SampleNetwork

/** Ten days of 50,000 parcels, accepted, delivered, and looked up. */
@Component
@Profile("replay")
class DayReplayRunner(
    private val index: TrackingIndex,
    private val deliveredWindow: DeliveredWindow?,
    private val parcels: ParcelService,
    private val courierLinks: CourierLinks,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val memory = ManagementFactory.getMemoryMXBean()
        for (day in 1..DAYS) {
            repeat(PARCELS_PER_DAY) { n -> parcel(day, n) }
            System.gc()
            val live = memory.heapMemoryUsage.used / 1_048_576.0
            println("%3d %8.1f".format(day, live))
            Thread.sleep(NIGHT)
        }
    }

    private fun parcel(day: Int, n: Int) {
        val trackingId = TrackingIds.format(day * 1_000_000L + n)
        var at = ParcelFeed.START
            .plus(Duration.ofDays(day.toLong()))
            .plusSeconds(n.toLong())
        index.register(trackingId, 1_000)
        for (type in ScanType.entries) {
            val hub = (n + type.ordinal) % SampleNetwork.HUBS
            index.addScan(trackingId, SampleNetwork.hub(hub), at, type)
            at = at.plus(Duration.ofHours(1))
        }
        parcels.trackingPage(trackingId)
        courierLinks.urlFor(trackingId)
        deliveredWindow?.delivered(trackingId)
    }

    private companion object {
        const val DAYS = 10
        const val PARCELS_PER_DAY = 50_000
        val NIGHT: Duration = Duration.ofSeconds(2)
    }
}
