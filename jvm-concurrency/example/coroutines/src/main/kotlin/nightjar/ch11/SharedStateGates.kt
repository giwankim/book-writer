package nightjar.ch11

import java.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import nightjar.common.FakeSupplier

class SearchCounter {
    var count = 0

    suspend fun increment() {
        val seen = count
        yield() // any suspension point will do
        count = seen + 1
    }
}

fun main() = runBlocking {
    val oneAtATime = Dispatchers.Default.limitedParallelism(1)
    val unguarded = SearchCounter()
    coroutineScope { repeat(1_000) { launch(oneAtATime) { unguarded.increment() } } }
    println("limitedParallelism(1): ${unguarded.count} of 1000")

    val mutex = Mutex()
    val guarded = SearchCounter()
    coroutineScope { repeat(1_000) { launch(Dispatchers.Default) { mutex.withLock { guarded.increment() } } } }
    println("Mutex:                 ${guarded.count} of 1000")

    val nested = withTimeoutOrNull(200.milliseconds) { mutex.withLock { mutex.withLock { "got it twice" } } }
    println("Mutex inside itself:   $nested after 200 ms")

    val cobalt = FakeSupplier.cobaltLimited(10, Duration.ofMillis(50))
    val permits = Semaphore(10)
    coroutineScope {
        repeat(200) { launch(Dispatchers.IO) { permits.withPermit { cobalt.quote("h-42") } } }
    }
    println("Semaphore(10):         ${cobalt.stats()}")
}
