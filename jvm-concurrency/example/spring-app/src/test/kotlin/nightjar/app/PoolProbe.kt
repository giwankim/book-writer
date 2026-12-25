package nightjar.app

import nightjar.common.FakeSupplier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.CannotCreateTransactionException

class PoolProbe {
    @Test
    fun `forty bookings and five connections`() = probe("V39-connection-pool", "PoolProbe") {
        withApp("spring.datasource.hikari.maximum-pool-size=5", "spring.datasource.hikari.connection-timeout=250") { context, _ ->
            val jdbc = context.getBean(JdbcClient::class.java)
            val naive = context.getBean(NaiveBookingService::class.java)
            val bookings = context.getBean(BookingService::class.java)
            val cobalt = FakeSupplier.cobalt()

            fun run(label: String, book: (Int) -> Long) {
                jdbc.sql("update hotel set rooms_left = 100").update()
                lateinit var results: List<Result<Long>>
                val took = millis { results = atOnce(40, book) }
                val busy = results.count { it.exceptionOrNull() is CannotCreateTransactionException }
                val other = results.filter { it.isFailure && it.exceptionOrNull() !is CannotCreateTransactionException }
                line("$label booked=${results.count { it.isSuccess }} busy=$busy other=${other.size}, $took ms")
                other.firstOrNull()?.let { line("  " + it.exceptionOrNull()) }
            }

            run("remote call inside the transaction:") { naive.bookHoldingConnection("h-42", "guest-$it") }
            run("remote call before the transaction:") {
                val quote = cobalt.quote("h-42")
                bookings.book("h-42", "guest-$it", quote.cents())
            }
            assertEquals(60, jdbc.sql("select rooms_left from hotel").query(Int::class.java).single())
        }
    }
}
