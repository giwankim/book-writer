@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package nightjar.ch13

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import nightjar.SuspendingServices
import nightjar.ch10.bestEffortQuotes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BestEffortQuotesTest {
    @Test
    fun `cobalt misses a 300 ms deadline`() = runTest {
        val services = SuspendingServices()

        val (quotes, realTime) = measureTimedValue {
            bestEffortQuotes(services.suppliers, "h-42", 300.milliseconds)
        }

        assertEquals(listOf("aurora", "birch"), quotes.map { it.supplier })
        assertEquals(300, currentTime) // virtual milliseconds, always exact
        assertEquals(1, services.cobalt.canceled.get())
        println("virtual time $currentTime ms, real time ${realTime.inWholeMilliseconds} ms")
    }
}
