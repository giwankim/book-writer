package nightjar.ch10

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import nightjar.timed

suspend fun attempt(label: String, block: suspend () -> String) {
    timed(label) {
        try {
            println("result: " + withTimeout(100.milliseconds) { block() })
        } catch (e: TimeoutCancellationException) {
            println("timed out: ${e.message}")
        }
    }
}

fun main() = runBlocking {
    attempt("delay") { delay(500); "done" }
    attempt("Thread.sleep") { Thread.sleep(500); "done" }
    attempt("runInterruptible") { runInterruptible(Dispatchers.IO) { Thread.sleep(500); "done" } }
}
