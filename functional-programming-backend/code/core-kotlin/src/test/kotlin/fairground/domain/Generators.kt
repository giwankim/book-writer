package fairground.domain

import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.Shrinker
import io.kotest.property.arbitrary.*
import java.time.Instant
import java.time.temporal.ChronoUnit.MICROS
import java.util.UUID

/** The same seed every time, so that a failure can be printed in a book. */
val FIXED = PropTestConfig(seed = 480, iterations = 1_000)

/** From one cent to $5,000.00. */
val anyAmount: Arb<Money> = Arb.long(1L..500_000L).map(Money::ofCents)

/** Simpler: the same cents with fewer dollars, the fewest first. */
private val fewerDollars = Shrinker<Money> { amount ->
    (amount.cents % 100 until amount.cents step 100).map(Money::ofCents)
}

val anyAmountShrunkByDollars: Arb<Money> =
    arbitrary(fewerDollars) { anyAmount.bind() }

/** Amounts that decide could let through. */
val payableAmount: Arb<Money> = Arb.long(MINIMUM.cents..500_000L).map(Money::ofCents)

val anyMemo: Arb<Memo> = Arb.string(1..Memo.MAX_LENGTH)
    .filter { it.isNotBlank() }
    .map { Memo.parse(it).getOrNull()!! }

val anyPayoutId: Arb<PayoutId> = Arb.bind(Arb.long(), Arb.long()) { high, low ->
    PayoutId(UUID(high, low))
}

val anyInstant: Arb<Instant> = Arb.long(0L..4_000_000_000_000_000L)
    .map { micros -> Instant.EPOCH.plus(micros, MICROS) }

val anyDetails: Arb<PayoutDetails> = Arb.bind(
    anyPayoutId, payableAmount, anyMemo, anyInstant,
) { id, amount, memo, at ->
    PayoutDetails(id, SellerId("S-1002"), amount, feeFor(amount), memo, at)
}

private val anyText: Arb<String> = Arb.string(1..20, Codepoint.az())

val anyPayout: Arb<Payout> = Arb.choice(
    anyDetails.map { Payout.InReview(it) },
    Arb.bind(anyDetails, anyInstant) { d, at -> Payout.Approved(d, at) },
    Arb.bind(anyDetails, anyText, anyInstant) { d, reason, at ->
        Payout.Rejected(d, reason, at)
    },
    Arb.bind(anyDetails, anyInstant, anyText, anyInstant) { d, approved, ref, closed ->
        Payout.Paid(d, approved, ref, closed)
    },
    Arb.bind(anyDetails, anyInstant, anyText, anyInstant) { d, approved, code, closed ->
        Payout.Failed(d, approved, code, closed)
    },
)

private val aPosition: Arb<Int> = Arb.int(0..5)

val anyMove: Arb<Move> = Arb.choice(
    payableAmount.map { Move.Request(it) },
    aPosition.map { Move.Approve(it) },
    aPosition.map { Move.Reject(it) },
    aPosition.map { Move.BankAccepts(it) },
    aPosition.map { Move.BankDeclines(it) },
)

val anyMovesPlain: Arb<List<Move>> = Arb.list(anyMove, 0..30)

/** Simpler: one move fewer, or one move made plainer. */
private val simplerMoves = Shrinker<List<Move>> { moves ->
    val small = Move.Request(MINIMUM)
    val shorter = moves.indices.map { i -> moves.take(i) + moves.drop(i + 1) }
    val plainer = moves.indices
        .filter { i -> moves[i] is Move.Request && moves[i] != small }
        .map { i -> moves.take(i) + small + moves.drop(i + 1) }
    shorter + plainer
}

val anyMoves: Arb<List<Move>> = arbitrary(simplerMoves) { anyMovesPlain.bind() }
