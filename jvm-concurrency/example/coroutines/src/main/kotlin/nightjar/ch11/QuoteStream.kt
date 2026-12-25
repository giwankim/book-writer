package nightjar.ch11

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import nightjar.SuspendingServices
import nightjar.common.Quote
import nightjar.timed

/** Emits each quote the moment it arrives. Nothing runs until someone collects. */
fun quoteStream(services: SuspendingServices, hotelId: String): Flow<Quote> = channelFlow {
    for (supplier in services.suppliers) {
        launch { send(supplier.quote(hotelId)) }
    }
}

fun main() = runBlocking {
    val services = SuspendingServices()
    val quotes = quoteStream(services, "h-42")
    println("flow created: ${services.cobalt}")

    val start = System.nanoTime()
    quotes.collect { println("  %3d ms  %s %d".format((System.nanoTime() - start) / 1_000_000, it.supplier, it.cents)) }
    quotes.collect { }
    println("collected twice: ${services.cobalt}")

    val again = SuspendingServices()
    timed("first()") { println("  ${quoteStream(again, "h-42").first()}") }
    println("after first(): ${again.cobalt}")
}
