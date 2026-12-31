package fairground.app.runs

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.springframework.context.annotation.AnnotationConfigApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.transaction.annotation.EnableTransactionManagement
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager

@Configuration
@EnableTransactionManagement
class AnnotatedConfig {
    @Bean fun transactions() = Database.transactions
    @Bean fun annotated() = Annotated()
}

/** BROKEN ON PURPOSE: @Transactional on a function that can suspend. */
open class Annotated {
    @Transactional
    open fun blocking() {
        println("in the body: transaction active = ${inTransaction()}")
        takeMoney()
        error("after the write")
    }

    @Transactional
    open suspend fun suspending() {
        println("in the body: transaction active = ${inTransaction()}")
        takeMoney()
        delay(10)
        println("after delay: transaction active = ${inTransaction()}")
        error("after the write")
    }

    private fun takeMoney() {
        Database.jdbc
            .sql("update sellers set available_cents = 0 where id = 'S-1002'").update()
    }

    private fun inTransaction() =
        TransactionSynchronizationManager.isActualTransactionActive()
}

fun main(args: Array<String>) = with(Database) {
    val annotated = AnnotationConfigApplicationContext(AnnotatedConfig::class.java)
        .getBean(Annotated::class.java)

    fun attempt(name: String, call: () -> Unit) {
        title(name)
        reset()
        try {
            call()
        } catch (e: Throwable) {
            println("threw $e")
        }
        println("balance ${balance("S-1002")} (started at 8500.00)")
    }

    if ("control" in args) attempt("@Transactional fun, an exception after the write") {
        annotated.blocking()
    }
    attempt("@Transactional suspend fun, the same exception, ${args.last()}") {
        runBlocking { annotated.suspending() }
    }
    close()
}
