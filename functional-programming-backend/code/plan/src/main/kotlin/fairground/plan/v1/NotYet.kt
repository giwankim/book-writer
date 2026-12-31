package fairground.plan.v1

import fairground.domain.Money
import fairground.domain.feeFor
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CompletableFuture

private var lines = 0

private fun feeAloud(amount: Money): Money {
    lines++
    println("  working out the fee for $amount")
    return feeFor(amount)
}

private fun scene(title: String, block: () -> Unit) {
    lines = 0
    println("--- $title")
    block()
    println("  $lines time(s)")
    println()
}

fun main() {
    val amount = Money.ofCents(48_000)

    scene("CompletableFuture: created, never asked") {
        CompletableFuture.supplyAsync { feeAloud(amount) }
        Thread.sleep(100)
    }
    scene("Deferred: created, never awaited") {
        runBlocking {
            async { feeAloud(amount) }
            delay(100)
        }
    }
    scene("Deferred: awaited twice") {
        runBlocking {
            val fee = async { feeAloud(amount) }
            println("  = ${fee.await()} and ${fee.await()}")
        }
    }
    scene("Plan: created, never run") {
        Plan.sync { feeAloud(amount) }
        Thread.sleep(100)
    }
    scene("Plan: run twice") {
        val fee = Plan.sync { feeAloud(amount) }
        println("  = ${fee.run(Unit)} and ${fee.run(Unit)}")
    }
}
