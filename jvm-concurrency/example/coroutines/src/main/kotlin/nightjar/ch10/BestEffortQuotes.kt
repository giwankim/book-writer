package nightjar.ch10

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import nightjar.SuspendingServices
import nightjar.SuspendingSupplier
import nightjar.common.Quote
import nightjar.common.SupplierException
import nightjar.timed

/** Whatever arrived in time. A slow or broken supplier is left out; cancellation passes through. */
suspend fun bestEffortQuotes(
    suppliers: List<SuspendingSupplier>,
    hotelId: String,
    deadline: Duration,
): List<Quote> = coroutineScope {
    suppliers.map { supplier ->
        async {
            try {
                withTimeoutOrNull(deadline) { supplier.quote(hotelId) }
            } catch (e: SupplierException) {
                null
            }
        }
    }.awaitAll().filterNotNull()
}

fun main() = runBlocking {
    val up = SuspendingServices()
    val quotes = timed("all suppliers up") { bestEffortQuotes(up.suppliers, "h-42", 300.milliseconds) }
    println("  ${quotes.map { "${it.supplier}=${it.cents}" }}, best ${quotes.minOf { it.cents }}")
    println("  ${up.cobalt}")

    val down = SuspendingServices()
    val fewer = timed("birch down") {
        bestEffortQuotes(listOf(down.aurora, down.birchDown, down.cobalt), "h-42", 300.milliseconds)
    }
    println("  ${fewer.map { "${it.supplier}=${it.cents}" }}")
}
