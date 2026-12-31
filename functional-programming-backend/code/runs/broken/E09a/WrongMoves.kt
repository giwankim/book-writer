import fairground.domain.*
import java.time.Instant

fun settleUnreviewed(payout: Payout.InReview, outcome: BankOutcome, now: Instant) =
    settle(payout, outcome, now)

fun approveTwice(payout: Payout.Approved, now: Instant) =
    approve(payout, now)

fun settleTwice(payout: Payout.Paid, outcome: BankOutcome, now: Instant) =
    settle(payout, outcome, now)
