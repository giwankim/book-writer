package fairground.app.runs

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import fairground.app.NOW
import fairground.app.TOMAS
import fairground.app.request
import fairground.app.usd
import fairground.domain.Payout
import fairground.domain.decide
import org.springframework.dao.DuplicateKeyException

data class AlreadyThere(val id: String)

fun main() = with(Database) {
    val payout = decide(request(TOMAS, "480.00"), TOMAS, usd("0"), NOW).getOrNull()!!

    // BROKEN ON PURPOSE: turns a database error into a value inside the transaction.
    fun insertAsEither(payout: Payout.Opened): Either<AlreadyThere, Unit> =
        try {
            store.insert(payout).right()
        } catch (e: DuplicateKeyException) {
            AlreadyThere("${payout.details.id}").left()
        }

    // Each attempt takes 480.00 from the balance before or after the failed insert.
    fun attempt(before: () -> Unit = {}, afterwards: () -> Unit = {}) {
        reset()
        store.insert(payout)
        try {
            val result = tx.execute {
                before()
                insertAsEither(payout).onLeft { println("caught    $it") }
                afterwards()
                "finished"
            }
            println("result    $result")
        } catch (e: Exception) {
            println("exception ${e::class.simpleName}")
            generateSequence<Throwable>(e.cause) { it.cause }
                .forEach { println("cause     ${it.message?.trim()}") }
        }
        println("balance   ${balance("S-1002")} (started at 8500.00)")
    }

    title("Catch the duplicate key, then use the same transaction")
    attempt(afterwards = { store.save(TOMAS.reserve(usd("480.00"))) })

    title("Write, catch the duplicate key, then just return")
    attempt(before = { store.save(TOMAS.reserve(usd("480.00"))) })
    close()
}
