package fairground.app.runs

import arrow.core.Either
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext

/** Stands in for a call to a bank that never answers. */
suspend fun callBank(attempt: Int): String {
    println("  attempt $attempt starts, active = ${currentCoroutineContext().isActive}")
    delay(3_000)
    return "BNK-000001"
}

/** BROKEN ON PURPOSE: runCatching also catches cancellation. */
suspend fun retryWithRunCatching(): String? {
    repeat(4) { n ->
        runCatching { callBank(n + 1) }.onSuccess { return it }
    }
    return null
}

suspend fun retryWithEitherCatch(): String? {
    repeat(4) { n ->
        Either.catch { callBank(n + 1) }.onRight { return it }
    }
    return null
}

fun main() = runBlocking {
    suspend fun cancelAfter100ms(retry: suspend () -> String?) {
        val job = launch {
            val answer = retry()
            println("  carries on with answer = $answer")
        }
        delay(100)
        println("  -- cancel --")
        job.cancelAndJoin()
        println("  job finished, cancelled = ${job.isCancelled}")
    }
    title("Cancel a retry loop built on runCatching")
    cancelAfter100ms { retryWithRunCatching() }
    title("Cancel the same loop built on Either.catch")
    cancelAfter100ms { retryWithEitherCatch() }

    title("What each one does with three exceptions")
    val failures: List<Pair<String, suspend () -> Unit>> = listOf(
        "IOException" to { throw IOException("connection reset") },
        "CancellationException" to { throw CancellationException("cancelled") },
        "withTimeout(50) runs out" to { withTimeout(50) { delay(1_000) } },
    )
    val catchers: List<Pair<String, suspend (suspend () -> Unit) -> Any>> = listOf(
        "runCatching" to { block -> runCatching { block() } },
        "Either.catch" to { block -> Either.catch { block() } },
    )
    for ((catcher, catch) in catchers) for ((failure, block) in failures) {
        val seen = try {
            catch(block)
            "becomes a value"
        } catch (e: Exception) {
            "thrown on: ${e::class.simpleName}"
        }
        println("%-13s %-25s %s".format(catcher, failure, seen))
    }

    title("Either.catch { withTimeout } inside a launched job")
    val job = launch {
        val answer = Either.catch { withTimeout(50) { delay(1_000) } }
        println("  got $answer")
    }
    job.join()
    println("  no line above; job cancelled = ${job.isCancelled}")
    println("  the parent never hears of it: active = $isActive")

    title("withTimeoutOrNull")
    val late = withTimeoutOrNull(50) { delay(1_000); "answer" }
    println("  its own limit runs out: $late")
    val outer = launch {
        val answer = withTimeoutOrNull(5_000) { delay(1_000); "answer" }
        println("  got $answer")
    }
    delay(50)
    outer.cancelAndJoin()
    println("  cancelled from outside: job cancelled = ${outer.isCancelled}")
}
