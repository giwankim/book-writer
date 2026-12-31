package fairground.domain

import arrow.core.Either
import java.util.UUID

/** One seller and their payouts, in memory: the state the moves act on. */
data class Ledger(val seller: Seller, val payouts: List<Payout> = emptyList())

/** `n` picks a payout by position; a move that does not fit changes nothing. */
sealed interface Move {
    data class Request(val amount: Money) : Move
    data class Approve(val n: Int) : Move
    data class Reject(val n: Int) : Move
    data class BankAccepts(val n: Int) : Move
    data class BankDeclines(val n: Int) : Move
}

typealias SettleStep = Ledger.(Payout, BankOutcome) -> Ledger

fun Ledger.after(
    move: Move, settling: SettleStep = Ledger::settled,
): Ledger = when (move) {
    is Move.Request -> request(move.amount)
    is Move.Approve -> when (val payout = payouts.getOrNull(move.n)) {
        is Payout.InReview -> replace(payout, approve(payout, NOW))
        else -> this
    }
    is Move.Reject -> when (val payout = payouts.getOrNull(move.n)) {
        is Payout.InReview -> replace(payout, reject(payout, "no", NOW)).release(payout)
        else -> this
    }
    is Move.BankAccepts -> payouts.getOrNull(move.n)
        ?.let { settling(it, BankOutcome.Accepted("BNK-1")) } ?: this
    is Move.BankDeclines -> payouts.getOrNull(move.n)
        ?.let { settling(it, BankOutcome.Declined("NO")) } ?: this
}

/** What the workflow does: only an approved payout can be settled. */
fun Ledger.settled(payout: Payout, outcome: BankOutcome): Ledger {
    if (payout !is Payout.Approved) return this
    val closed = settle(payout, outcome, NOW)
    val next = replace(payout, closed)
    return if (closed is Payout.Failed) next.release(payout) else next
}

private fun Ledger.request(amount: Money): Ledger {
    val id = PayoutId(UUID(0, payouts.size.toLong()))
    val request = PayoutRequest(id, seller.id, amount, Memo.parse("move").getOrNull()!!)
    return when (val decision = decide(request, seller, usd("0.00"), NOW)) {
        is Either.Left -> this
        is Either.Right -> Ledger(seller.reserve(amount), payouts + decision.value)
    }
}

fun Ledger.replace(old: Payout, new: Payout) =
    copy(payouts = payouts.map { if (it.details.id == old.details.id) new else it })

fun Ledger.release(payout: Payout) =
    copy(seller = seller.release(payout.details.amount))

/** Money that has left the balance and not come back. */
fun Ledger.committed(): Money = payouts
    .filter { it !is Payout.Rejected && it !is Payout.Failed }
    .fold(usd("0.00")) { sum, payout -> sum + payout.details.amount }
