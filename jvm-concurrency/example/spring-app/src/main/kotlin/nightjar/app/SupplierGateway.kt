package nightjar.app

import java.time.Duration
import nightjar.common.FakeSupplier
import nightjar.common.Quote
import org.springframework.resilience.annotation.ConcurrencyLimit
import org.springframework.stereotype.Component

/** Cobalt accepts 10 calls at a time. The limit lives next to the resource it protects. */
@Component
class SupplierGateway {
    private val cobalt = FakeSupplier.cobaltLimited(10, Duration.ofMillis(50))

    @ConcurrencyLimit(10)
    fun cobaltQuote(hotelId: String): Quote = cobalt.quote(hotelId)

    fun cobaltStats() = cobalt.stats()
}
