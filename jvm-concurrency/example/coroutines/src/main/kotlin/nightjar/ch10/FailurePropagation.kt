package nightjar.ch10

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import nightjar.SuspendingServices
import nightjar.common.SupplierException
import nightjar.timed

/** One failure cancels the siblings and reaches the caller. */
suspend fun allOrNothing(services: SuspendingServices) = coroutineScope {
    val birch = async { services.birchDown.quote("h-42") }
    val cobalt = async { services.cobalt.quote("h-42") }
    listOf(birch.await(), cobalt.await())
}

/** A failure stays in its own child until somebody awaits it. */
suspend fun independently(services: SuspendingServices) = supervisorScope {
    val birch = async { services.birchDown.quote("h-42") }
    val cobalt = async { services.cobalt.quote("h-42") }
    try {
        println("  birch: ${birch.await()}")
    } catch (e: SupplierException) {
        println("  birch: ${e.message}")
    }
    println("  cobalt: ${cobalt.await()}")
}

suspend fun scopes() {
    val first = SuspendingServices()
    println("coroutineScope")
    try {
        timed("  took") { allOrNothing(first) }
    } catch (e: SupplierException) {
        println("  caller got: ${e.message}")
    }
    println("  ${first.cobalt}")

    val second = SuspendingServices()
    println("supervisorScope")
    timed("  took") { independently(second) }
    println("  ${second.cobalt}")

    println("launch { withTimeout(...) }")
    coroutineScope {
        val child = launch { withTimeout(10.milliseconds) { delay(1_000) } }
        child.join()
        println("  child canceled = ${child.isCancelled}, and nobody was told")
    }
    println("  parent finished normally")
}

suspend fun joins() {
    val quiet = CoroutineExceptionHandler { _, e -> println("  handler saw: ${e.message}") }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + quiet)

    val failed = scope.launch { throw SupplierException("birch is down") }
    println("join():    " + runCatching { failed.join() })
    println("joinAll(): " + runCatching { joinAll(failed) })
    println("isCompleted=${failed.isCompleted} isCancelled=${failed.isCancelled}")

    val deferred = scope.async { throw SupplierException("birch is down") }
    println("Deferred.join():  " + runCatching { deferred.join() })
    println("Deferred.await(): " + runCatching<Unit> { deferred.await() })
}

fun main(args: Array<String>) = runBlocking {
    if (args[0] == "join") joins() else scopes()
}
