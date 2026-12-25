package nightjar.ch09

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

val cores = Runtime.getRuntime().availableProcessors()

/** Wrong on purpose: an ordinary function that hides runBlocking. */
fun scoreBlocking(everyoneIsHere: CountDownLatch): Int = runBlocking {
    everyoneIsHere.countDown()
    everyoneIsHere.await() // every Default thread is now inside a runBlocking
    withContext(Dispatchers.Default) { 46 }
}

suspend fun score(): Int = coroutineScope {
    async(Dispatchers.Default) { delay(10); 46 }.await()
}

fun main() {
    runBlocking(Dispatchers.Default) {
        List(cores) { launch { score() } }.joinAll()
        println("suspending version: $cores of $cores finished")
    }
    val finished = AtomicInteger()
    thread(isDaemon = true) {
        runBlocking {
            val here = CountDownLatch(cores)
            repeat(cores) {
                launch(Dispatchers.Default) { scoreBlocking(here); finished.incrementAndGet() }
            }
        }
    }
    TimeUnit.SECONDS.sleep(5)
    println("nested runBlocking: $finished of $cores finished after 5 seconds, giving up")
}
