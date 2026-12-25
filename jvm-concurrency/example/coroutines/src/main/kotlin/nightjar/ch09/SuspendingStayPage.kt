package nightjar.ch09

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import nightjar.SuspendingServices
import nightjar.common.StayPage
import nightjar.timed

val services = SuspendingServices()
val threadsSeen: MutableSet<String> = ConcurrentHashMap.newKeySet()

/** Suspending functions run one after another unless you say otherwise. */
suspend fun loadInOrder(hotelId: String): StayPage {
    val hotel = services.hotel(hotelId)
    val score = services.reviewTenths(hotelId)
    val quotes = services.suppliers.map { it.quote(hotelId) }
    return StayPage(hotel, score, quotes)
}

suspend fun load(hotelId: String): StayPage = coroutineScope {
    val hotel = async { services.hotel(hotelId) }
    val score = async { services.reviewTenths(hotelId) }
    val quotes = services.suppliers.map { supplier ->
        async {
            supplier.quote(hotelId).also { threadsSeen += Thread.currentThread().name }
        }
    }
    StayPage(hotel.await(), score.await(), quotes.awaitAll())
}

fun main() = runBlocking {
    timed("in order") { loadInOrder("h-42") }
    val page = timed("coroutineScope + async") { load("h-42") }
    println("best: ${page.bestQuote()}")
    println("threads used: $threadsSeen")
}
