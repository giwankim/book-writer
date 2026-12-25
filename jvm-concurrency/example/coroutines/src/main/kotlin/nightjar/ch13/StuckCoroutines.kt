@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package nightjar.ch13

import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.debug.DebugProbes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Waits for a price that never comes. */
suspend fun waitForPrice(price: CompletableDeferred<Int>): Int = price.await() + 0

fun main() {
    DebugProbes.install()
    runBlocking {
        val neverCompleted = CompletableDeferred<Int>()
        val stuck = launch(Dispatchers.Default + CoroutineName("refresh-h-42")) { waitForPrice(neverCompleted) }
        delay(200)

        val inThreads = Thread.getAllStackTraces().values.flatMap { it.toList() }.count { "waitForPrice" in it.toString() }
        println("frames mentioning waitForPrice in a thread dump: $inThreads")

        val out = ByteArrayOutputStream()
        DebugProbes.dumpCoroutines(PrintStream(out))
        println(out)
        stuck.cancel()
    }
}
