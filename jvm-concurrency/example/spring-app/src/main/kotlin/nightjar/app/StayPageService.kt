package nightjar.app

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import nightjar.common.FakeSupplier
import nightjar.common.HotelCatalog
import nightjar.common.ReviewService
import nightjar.common.StayPage
import org.springframework.stereotype.Service

@Service
class StayPageService {
    private val catalog = HotelCatalog()
    private val reviews = ReviewService()
    private val suppliers = listOf(FakeSupplier.aurora(), FakeSupplier.birch(), FakeSupplier.cobalt())

    fun load(hotelId: String): StayPage =
        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val hotel = executor.submit(Callable { catalog.find(hotelId) })
            val score = executor.submit(Callable { reviews.scoreTenths(hotelId) })
            val quotes = suppliers.map { executor.submit(Callable { it.quote(hotelId) }) }
            StayPage(hotel.get(), score.get(), quotes.map { it.get() })
        }

    /** The same blocking clients, called from a coroutine. */
    suspend fun loadSuspending(hotelId: String): StayPage = coroutineScope {
        val hotel = async { blocking { catalog.find(hotelId) } }
        val score = async { blocking { reviews.scoreTenths(hotelId) } }
        val quotes = suppliers.map { async { blocking { it.quote(hotelId) } } }
        StayPage(hotel.await(), score.await(), quotes.awaitAll())
    }

    private suspend fun <T> blocking(call: () -> T): T = runInterruptible(Dispatchers.IO) { call() }
}
