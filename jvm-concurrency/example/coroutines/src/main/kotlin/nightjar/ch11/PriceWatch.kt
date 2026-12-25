package nightjar.ch11

import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** Ten quick price changes meet a slow reader: once as state, once as a queue. */
fun main() = runBlocking {
    val price = MutableStateFlow(12900)
    val seen = mutableListOf<Int>()
    val screen = launch { price.collect { seen += it; delay(50) } }
    delay(10)
    for (i in 1..10) {
        price.value = 12900 + i * 100
        delay(10)
    }
    delay(200)
    screen.cancelAndJoin()
    println("StateFlow reader saw: $seen")

    val changes = Channel<Int>(capacity = 4)
    val start = System.nanoTime()
    fun now() = (System.nanoTime() - start) / 1_000_000
    val audit = launch {
        val received = mutableListOf<Int>()
        for (cents in changes) { received += cents; delay(50) }
        println("Channel reader got:   $received")
    }
    for (i in 1..10) {
        val before = now()
        changes.send(12900 + i * 100)
        println("  send %2d at %3d ms%s".format(i, now(), if (now() - before > 5) "  (waited)" else ""))
    }
    changes.close()
    audit.join()
}
