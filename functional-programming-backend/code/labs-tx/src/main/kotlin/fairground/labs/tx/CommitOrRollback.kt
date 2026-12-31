package fairground.labs.tx

import fairground.domain.Money
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.jdbc.core.simple.JdbcClient

@SpringBootApplication
class CommitOrRollback

fun main() {
    val context = SpringApplicationBuilder(CommitOrRollback::class.java).run()
    val service = context.getBean(Reservations::class.java)
    val db = context.getBean(JdbcClient::class.java)

    fun balance() = Money.ofCents(
        db.sql("select available_cents from sellers where id = 'S-1001'")
            .query(Long::class.java).single(),
    )

    fun check(label: String, call: () -> Any?) {
        db.sql("update sellers set available_cents = 124000 where id = 'S-1001'").update()
        try { call() } catch (_: Refused) {} catch (_: RefusedChecked) {}
        val after = balance()
        val verdict = if (after == Money.ofCents(124_000)) "rolled back" else "COMMITTED"
        println("%-38s %8s  %s".format(label, after, verdict))
    }

    println("%-38s %8s".format("the method", "balance"))
    check("returns a value") { service.succeeds() }
    check("throws an unchecked exception") { service.throwsUnchecked() }
    check("throws a checked exception") { service.throwsChecked() }
    check("returns Vavr Either.left") { service.vavrLeft() }
    check("returns Vavr Try.failure, unchecked") { service.vavrTry() }
    check("returns Vavr Try.failure, checked") { service.vavrTryChecked() }
    check("returns Arrow Either.Left") { service.arrowLeft() }
    check("returns kotlin.Result.failure") { service.kotlinResult() }
    check("returns a failed CompletableFuture") { service.failedFuture() }
    context.close()
}
