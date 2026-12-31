package fairground.app.runs

import fairground.app.NOW
import fairground.app.ResendStuck
import fairground.app.SendPayout
import fairground.app.TOMAS
import fairground.app.request
import fairground.app.usd
import fairground.domain.Payout
import fairground.domain.decide
import java.time.Duration
import kotlinx.coroutines.runBlocking

fun main() = with(Database) {
    reset()
    fun approve(id: String, ago: Duration) {
        val at = NOW - ago
        val payout = decide(request(TOMAS, "480.00", id), TOMAS, usd("0"), at).getOrNull()
        store.insert(payout as Payout.Approved)
    }
    (1..6).forEach { approve("100$it", ago = Duration.ofMinutes(2)) }
    approve("2001", ago = Duration.ofSeconds(30))
    Bank.script("ok")

    val sendPayout = SendPayout(tx, store, Bank.client, clock)
    val resendStuck = ResendStuck(tx, store, sendPayout, clock)

    title("Six payouts approved 2 minutes ago, one approved 30 seconds ago")
    println("APPROVED ${count("status = 'APPROVED'")}")

    title("resendStuck()")
    println("settled  ${runBlocking { resendStuck() }}")
    println("PAID     ${count("status = 'PAID' and seller_id = 'S-1002'")}")
    println("APPROVED ${count("status = 'APPROVED'")}")
    println("bank     ${Bank.stats()}")

    title("resendStuck() again")
    println("settled  ${runBlocking { resendStuck() }}")
    println("bank     ${Bank.stats()}")
    close()
}
