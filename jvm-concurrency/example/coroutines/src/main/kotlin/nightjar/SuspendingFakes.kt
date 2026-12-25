package nightjar

import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import nightjar.common.Hotel
import nightjar.common.Quote
import nightjar.common.SupplierException

interface SuspendingSupplier {
    val name: String
    suspend fun quote(hotelId: String): Quote
}

/** Same latencies and prices as the blocking fakes, but waiting with delay(). */
class FakeSuspendingSupplier(
    override val name: String,
    private val latency: Duration,
    private val cents: Int,
    private val down: Boolean = false,
) : SuspendingSupplier {
    val started = AtomicInteger()
    val completed = AtomicInteger()
    val canceled = AtomicInteger()

    override suspend fun quote(hotelId: String): Quote {
        started.incrementAndGet()
        try {
            delay(latency)
        } catch (e: CancellationException) {
            canceled.incrementAndGet()
            throw e
        }
        if (down) throw SupplierException("$name is down")
        completed.incrementAndGet()
        return Quote(name, hotelId, cents)
    }

    override fun toString() = "$name started=$started completed=$completed canceled=$canceled"
}

class SuspendingServices {
    val aurora = FakeSuspendingSupplier("aurora", 150.milliseconds, 14900)
    val birch = FakeSuspendingSupplier("birch", 250.milliseconds, 13900)
    val cobalt = FakeSuspendingSupplier("cobalt", 400.milliseconds, 12900)
    val birchDown = FakeSuspendingSupplier("birch", 100.milliseconds, 13900, down = true)
    val suppliers: List<SuspendingSupplier> = listOf(aurora, birch, cobalt)

    suspend fun hotel(hotelId: String): Hotel {
        delay(80.milliseconds)
        return Hotel(hotelId, "Harbor Lane Hotel", "Lisbon")
    }

    suspend fun reviewTenths(hotelId: String): Int {
        delay(120.milliseconds)
        return 46
    }
}

/** Runs the block and prints "label: 408 ms", even if it throws. */
suspend fun <T> timed(label: String, block: suspend () -> T): T {
    val start = System.nanoTime()
    try {
        return block()
    } finally {
        println("$label: ${(System.nanoTime() - start) / 1_000_000} ms")
    }
}
