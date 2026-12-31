package fairground.plan.shop

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import fairground.domain.*
import fairground.domain.SellerStatus.ACTIVE
import fairground.domain.SellerStatus.SUSPENDED
import fairground.domain.Tier.ESTABLISHED
import fairground.domain.Tier.STARTER
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset.UTC
import java.util.UUID

/** Answers from a script, then "ok" for ever. Says what it is asked to do. */
class ScriptedBank(vararg answers: String, private val aloud: Boolean = true) : Bank {
    private val script = ArrayDeque(answers.toList())
    private var sessions = 0
    private var references = 0
    private val open = mutableSetOf<String>()
    val openSessions: Int get() = open.size

    override fun openSession(): Either<BankUnavailable, String> {
        val session = "session-${++sessions}"
        open += session
        say("open $session")
        return session.right()
    }

    override fun transfer(
        session: String, payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> {
        val answer = script.removeFirstOrNull() ?: "ok"
        say("transfer ${payout.details.net} -> $answer")
        return when (answer) {
            "ok" -> BankOutcome.Accepted("BNK-%06d".format(++references)).right()
            "decline" -> BankOutcome.Declined("ACCOUNT_CLOSED").right()
            "down" -> BankUnavailable("503").left()
            else -> error("the client does not understand '$answer'")
        }
    }

    override fun closeSession(session: String) {
        open -= session
        say("close $session")
    }

    private fun say(line: String) { if (aloud) println("  bank: $line") }
}

/** The sellers and payouts of db/seed.sql. */
fun sampleShop(bank: Bank) = Shop(
    Store(
        listOf(
            seller("S-1001", "Ines Moreau Ceramics", ACTIVE, STARTER, "1240.00"),
            seller("S-1002", "Tomas Okafor Prints", ACTIVE, ESTABLISHED, "8500.00"),
            seller("S-1003", "Juniper Leatherworks", SUSPENDED, STARTER, "300.00"),
            seller("S-1004", "Small Hours Candles", ACTIVE, STARTER, "60.00"),
        ),
        listOf(
            paid(1, "1900.00", "Studio rent", "2026-12-03T09:00:00Z"),
            paid(2, "1900.00", "Glaze order", "2026-12-08T09:00:00Z"),
            paid(3, "900.00", "Market stall", "2026-12-12T09:00:00Z"),
        ),
    ),
    bank,
    Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), UTC),
)

fun sampleRequest(sellerId: String, amount: String, idEnd: String = "0480"): PayoutRequest =
    parseRequest(
        sellerId,
        RawPayoutRequest(
            "00000000-0000-4000-8000-00000000$idEnd", amount, "December kiln fund",
        ),
    ).orThrow()

private fun paid(number: Int, amount: String, memo: String, at: String): Payout.Paid {
    val money = Money.parse(amount).orThrow()
    val time = Instant.parse(at)
    val id = PayoutId(UUID.fromString("00000000-0000-4000-8000-%012d".format(number)))
    val details = PayoutDetails(
        id, SellerId("S-1001"), money, feeFor(money), Memo.parse(memo).orThrow(), time,
    )
    return Payout.Paid(details, time, "BNK-90000$number", time.plusSeconds(1))
}

private fun seller(
    id: String, name: String, status: SellerStatus, tier: Tier, available: String,
) =
    Seller(SellerId(id), name, status, tier, Money.parse(available).orThrow())

private fun <A> Either<*, A>.orThrow(): A = fold({ error("bad sample data: $it") }, { it })
