package nightjar.ch10

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import nightjar.SuspendingServices
import nightjar.common.SupplierException

val cobalt = SuspendingServices().cobalt

fun save(cents: Int) = println("  saved price $cents")

/** Wrong on purpose: runCatching also catches CancellationException. */
suspend fun refreshPriceBroken() {
    val cents = runCatching { cobalt.quote("h-42").cents }.getOrElse { 0 }
    save(cents)
}

suspend fun refreshPrice() {
    val cents = try {
        cobalt.quote("h-42").cents
    } catch (e: SupplierException) { // only the failure we expect
        println("  no price: ${e.message}")
        return
    }
    save(cents)
}

suspend fun CoroutineScope.cancelAfter100Ms(label: String, block: suspend () -> Unit) {
    println(label)
    val job = launch { block() }
    delay(100)
    job.cancelAndJoin()
    println("  canceled")
}

fun main() = runBlocking {
    cancelAfter100Ms("runCatching:") { refreshPriceBroken() }
    cancelAfter100Ms("catch SupplierException:") { refreshPrice() }
}
