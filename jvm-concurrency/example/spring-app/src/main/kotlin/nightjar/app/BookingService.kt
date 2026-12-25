package nightjar.app

import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

class SoldOutException(hotelId: String) : RuntimeException("no rooms left in $hotelId")

@Service
class BookingService(private val jdbc: JdbcClient) {

    /** Short on purpose: two statements, no remote calls. */
    @Transactional
    fun book(hotelId: String, guest: String, priceCents: Int): Long {
        val updated = jdbc
            .sql("update hotel set rooms_left = rooms_left - 1 where id = ? and rooms_left > 0")
            .param(hotelId)
            .update()
        if (updated == 0) throw SoldOutException(hotelId)
        return jdbc.insertBooking(hotelId, guest, priceCents)
    }
}

internal fun JdbcClient.insertBooking(hotelId: String, guest: String, priceCents: Int): Long {
    val key = GeneratedKeyHolder()
    sql("insert into booking (hotel_id, guest, price_cents) values (?, ?, ?)")
        .params(hotelId, guest, priceCents)
        .update(key, "id")
    return key.key!!.toLong()
}
