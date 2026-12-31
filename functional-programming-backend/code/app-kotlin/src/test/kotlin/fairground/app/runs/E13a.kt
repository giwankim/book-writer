package fairground.app.runs

import arrow.core.Either
import arrow.core.raise.either
import arrow.fx.coroutines.resourceScope
import arrow.resilience.Schedule
import arrow.resilience.retryEither
import fairground.app.BankApi
import fairground.app.BankClient
import fairground.app.NOW
import fairground.app.TOMAS
import fairground.app.request
import fairground.app.usd
import fairground.app.within
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.decide
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue
import kotlinx.coroutines.runBlocking

/** BROKEN ON PURPOSE: HttpBankClient, except that every attempt has a new key. */
class FreshKeyBankClient(private val api: BankApi) : BankClient {
    private val retries =
        Schedule.exponential<BankUnavailable>(100.milliseconds) and Schedule.recurs(3)

    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> = resourceScope {
        either {
            val session = install({ api.openSession().bind() }) { id, _ ->
                api.closeSession(id)
            }
            retries.retryEither {
                val newId = PayoutId(UUID.randomUUID())
                val renamed = payout.copy(details = payout.details.copy(id = newId))
                within(2.seconds) { api.transfer(session, renamed) }
            }.bind()
        }
    }
}

fun approved(amount: String, id: String = "0480"): Payout.Approved =
    decide(request(TOMAS, amount, id), TOMAS, usd("0"), NOW).getOrNull()
        as Payout.Approved

fun main() {
    fun attempt(client: BankClient) {
        val (result, time) = measureTimedValue {
            runBlocking { client.send(approved("480.00")) }
        }
        println("result   $result")
        println("elapsed  %.1f s".format(time.inWholeMilliseconds / 1000.0))
        println(Bank.log())
        println("bank     ${Bank.stats()}")
    }
    Bank.script("ok")
    runBlocking { Bank.client.send(approved("20.00", "0001")) }   // warm up

    title("The bank says slow, ok. Same key on every attempt")
    Bank.script("slow", "ok")
    attempt(Bank.client)

    title("The bank says slow, ok. A new key on every attempt")
    Bank.script("slow", "ok")
    attempt(FreshKeyBankClient(Bank.api))

    title("The bank says slow four times. Same key")
    Bank.script("slow", "slow", "slow", "slow")
    attempt(Bank.client)
}
