package waybill.spring

import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Component

@Component
class CourierLinks(private val couriers: CourierReloader) {
    @Cacheable("courier-links")
    fun urlFor(trackingId: String): String =
        couriers.current.trackingUrl(trackingId)
}
