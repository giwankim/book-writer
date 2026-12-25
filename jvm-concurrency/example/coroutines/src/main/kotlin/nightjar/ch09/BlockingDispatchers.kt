package nightjar.ch09

import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** How many of 300 blocking calls does each dispatcher run at the same moment? */
suspend fun peak(label: String, dispatcher: CoroutineDispatcher) {
    val running = AtomicInteger()
    val peak = AtomicInteger()
    coroutineScope {
        repeat(300) {
            launch(dispatcher) {
                peak.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                Thread.sleep(200) // blocks the thread, like JDBC does
                running.decrementAndGet()
            }
        }
    }
    println("%-28s %3d at a time".format(label, peak.get()))
}

fun main() = runBlocking {
    println("${Runtime.getRuntime().availableProcessors()} processors")
    peak("Dispatchers.Default", Dispatchers.Default)
    peak("Dispatchers.IO", Dispatchers.IO)
    peak("IO.limitedParallelism(100)", Dispatchers.IO.limitedParallelism(100))
    Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher().use { virtual ->
        peak("virtual thread dispatcher", virtual)
    }
}
