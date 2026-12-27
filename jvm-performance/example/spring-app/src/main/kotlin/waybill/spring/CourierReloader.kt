package waybill.spring

import org.springframework.scheduling.TaskScheduler
import org.springframework.stereotype.Component
import waybill.courier.CourierAdapter
import waybill.courier.CourierLoader

/** Holds the courier's adapter and, when asked to, replaces it. */
@Component
class CourierReloader(
    private val loader: CourierLoader,
    private val waybill: WaybillProperties,
    scheduler: TaskScheduler,
) {
    @Volatile
    final var current: CourierAdapter = loader.load(waybill.courierJar)
        private set

    init {
        val period = waybill.courier.reloadEvery
        if (!period.isZero) {
            scheduler.scheduleWithFixedDelay(::reload, period)
        }
    }

    private fun reload() {
        val previous = current
        current = loader.load(waybill.courierJar)
        loader.unload(previous)
    }
}
