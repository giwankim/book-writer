package fairground.domain

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.zipOrAccumulate
import java.time.Instant

val MINIMUM: Money = Money.ofCents(1_000)
val REVIEW_FROM: Money = Money.ofCents(200_000)
private const val MIN_FEE = 50L
private const val MAX_FEE = 2_000L

/** One percent, rounded half up to the cent, between $0.50 and $20.00. */
fun feeFor(amount: Money): Money =
    Money.ofCents(((amount.cents + 50) / 100).coerceIn(MIN_FEE, MAX_FEE))

fun parseRequest(
    sellerId: String,
    raw: RawPayoutRequest,
): Either<PayoutRefused.InvalidRequest, PayoutRequest> =
    either {
        zipOrAccumulate(
            { PayoutId.parse(raw.payoutId.orEmpty()).bind() },
            { Money.parse(raw.amount.orEmpty()).bind() },
            { Memo.parse(raw.memo.orEmpty()).bind() },
        ) { id, amount, memo -> PayoutRequest(id, SellerId(sellerId), amount, memo) }
    }.mapLeft { errors -> PayoutRefused.InvalidRequest(errors) }

fun decide(
    request: PayoutRequest,
    seller: Seller,
    usedThisMonth: Money,
    now: Instant,
): Either<PayoutRefused, Payout.Opened> = either {
    val amount = request.amount
    val limit = seller.tier.monthlyLimit

    ensure(seller.status == SellerStatus.ACTIVE) { PayoutRefused.SellerSuspended(seller.id) }
    ensure(amount >= MINIMUM) { PayoutRefused.BelowMinimum(MINIMUM, amount) }
    ensure(amount <= seller.available) { PayoutRefused.InsufficientBalance(seller.available, amount) }
    ensure(usedThisMonth + amount <= limit) {
        PayoutRefused.MonthlyLimitExceeded(limit, usedThisMonth, amount)
    }

    val details = PayoutDetails(request.payoutId, seller.id, amount, feeFor(amount), request.memo, now)
    if (amount >= REVIEW_FROM) Payout.InReview(details) else Payout.Approved(details, now)
}

fun approve(payout: Payout.InReview, now: Instant): Payout.Approved =
    Payout.Approved(payout.details, now)

fun reject(payout: Payout.InReview, reason: String, now: Instant): Payout.Rejected =
    Payout.Rejected(payout.details, reason, now)

fun settle(payout: Payout.Approved, outcome: BankOutcome, now: Instant): Payout.Settled =
    when (outcome) {
        is BankOutcome.Accepted -> Payout.Paid(payout.details, payout.approvedAt, outcome.reference, now)
        is BankOutcome.Declined -> Payout.Failed(payout.details, payout.approvedAt, outcome.code, now)
    }
