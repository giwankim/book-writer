package nightjar.app

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient

class LastRoomProbe {
    @Test
    fun `one room, many rounds`() = probe("V40-last-room-in-the-database", "LastRoomProbe") {
        withApp { context, _ ->
            val jdbc = context.getBean(JdbcClient::class.java)
            val naive = context.getBean(NaiveBookingService::class.java)
            val bookings = context.getBean(BookingService::class.java)
            val rounds = 2_000

            fun oversold(book: (String) -> Long): Int = (1..rounds).count {
                jdbc.sql("delete from booking").update()
                jdbc.sql("update hotel set rooms_left = 1").update()
                atOnce(8) { guest -> book("guest-$guest") }
                jdbc.sql("select count(*) from booking").query(Int::class.java).single() > 1
            }

            line("$rounds rounds, 8 guests, 1 room")
            line("  @Synchronized + @Transactional: ${oversold { naive.bookSynchronized("h-42", it, 12900) }} rounds oversold")
            val fixed = oversold { bookings.book("h-42", it, 12900) }
            line("  conditional update:             $fixed rounds oversold")
            assertEquals(0, fixed)
        }
    }
}
