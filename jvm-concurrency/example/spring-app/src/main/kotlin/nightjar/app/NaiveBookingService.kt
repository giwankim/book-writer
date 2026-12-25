package nightjar.app

import nightjar.common.FakeSupplier
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Two ways to get booking wrong. The controller never uses this class. */
@Service
class NaiveBookingService(private val jdbc: JdbcClient) {
    private val cobalt = FakeSupplier.cobalt()

    /** The lock is released when the method returns. The commit happens after that. */
    @Transactional
    @Synchronized
    fun bookSynchronized(hotelId: String, guest: String, priceCents: Int): Long {
        if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
        takeRoom(hotelId)
        return jdbc.insertBooking(hotelId, guest, priceCents)
    }

    /** Holds a database connection while it waits 400 ms for a supplier. */
    @Transactional
    fun bookHoldingConnection(hotelId: String, guest: String): Long {
        if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
        val quote = cobalt.quote(hotelId)
        takeRoom(hotelId)
        return jdbc.insertBooking(hotelId, guest, quote.cents())
    }

    private fun roomsLeft(hotelId: String): Int =
        jdbc.sql("select rooms_left from hotel where id = ?").param(hotelId).query(Int::class.java).single()

    private fun takeRoom(hotelId: String) {
        jdbc.sql("update hotel set rooms_left = rooms_left - 1 where id = ?").param(hotelId).update()
    }
}
