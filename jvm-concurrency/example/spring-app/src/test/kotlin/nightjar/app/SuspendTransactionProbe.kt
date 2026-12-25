package nightjar.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager

/** The same body twice: insert, wait 200 ms, fail. */
@Component
class TransactionalSubject(private val jdbc: JdbcClient) {
    private fun note(point: String) = println(
        "MARK $point: transaction active=${TransactionSynchronizationManager.isActualTransactionActive()} " +
            "on ${Thread.currentThread().name}",
    )

    @Transactional
    suspend fun suspending() {
        note("before insert")
        jdbc.insertBooking("h-42", "ana", 12900)
        delay(200)
        note("after delay")
        error("something failed after the insert")
    }

    @Transactional
    fun blocking() {
        note("before insert")
        jdbc.insertBooking("h-42", "ana", 12900)
        Thread.sleep(200)
        note("after sleep")
        error("something failed after the insert")
    }
}

@ExtendWith(OutputCaptureExtension::class)
class SuspendTransactionProbe {
    @Test
    fun `who commits what`(output: CapturedOutput) = probe("V41-suspend-transaction", "SuspendTransactionProbe") {
        withApp("logging.level.org.springframework.jdbc.support.JdbcTransactionManager=debug") { context, _ ->
            val jdbc = context.getBean(JdbcClient::class.java)
            val subject = context.getBean(TransactionalSubject::class.java)
            fun rows() = jdbc.sql("select count(*) from booking").query(Int::class.java).single()

            fun observe(label: String, call: () -> Unit) {
                jdbc.sql("delete from booking").update()
                val from = output.all.length
                val worker = Thread.ofPlatform().name("caller").start { runCatching(call).onFailure { println("MARK caller got: ${it.message}") } }
                Thread.sleep(120)
                println("MARK another connection sees ${rows()} row(s) during the wait")
                worker.join()
                line(label)
                output.all.substring(from).lines()
                    .filter { "MARK" in it || "Creating new transaction" in it || "Initiating transaction" in it }
                    .forEach { l -> line("  " + if ("MARK" in l) l.substringAfter("MARK ") else "[log] " + l.substringAfterLast(" : ").substringBefore(" with name")) }
                line("  rows left afterwards: ${rows()}")
            }

            observe("@Transactional fun") { subject.blocking() }
            observe("@Transactional suspend fun") { runBlocking { subject.suspending() } }
        }
    }
}
