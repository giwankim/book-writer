package nightjar.app

import nightjar.common.StayPage
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.transaction.CannotCreateTransactionException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class StayController(
    private val stayPages: StayPageService,
    private val suppliers: SupplierGateway,
    private val bookings: BookingService,
) {
    @GetMapping("/stays/{hotelId}")
    fun page(@PathVariable hotelId: String): StayPage = stayPages.load(hotelId)

    @GetMapping("/stays/{hotelId}/suspending")
    suspend fun pageSuspending(@PathVariable hotelId: String): StayPage = stayPages.loadSuspending(hotelId)

    @PostMapping("/stays/{hotelId}/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    fun book(@PathVariable hotelId: String, @RequestParam guest: String): Map<String, Long> {
        val quote = suppliers.cobaltQuote(hotelId) // slow, so it finishes before the transaction starts
        return mapOf("bookingId" to bookings.book(hotelId, guest, quote.cents()))
    }

    @ExceptionHandler
    fun soldOut(e: SoldOutException) = error(HttpStatus.CONFLICT, "SOLD_OUT")

    @ExceptionHandler
    fun noConnection(e: CannotCreateTransactionException) = error(HttpStatus.SERVICE_UNAVAILABLE, "BUSY")

    private fun error(status: HttpStatus, code: String) = ResponseEntity.status(status).body(mapOf("error" to code))
}
