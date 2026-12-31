package fairground.zio.domain

import fairground.zio.domain.PayoutRefused.*
import java.time.Instant

val Minimum: Money = Money.ofCents(1_000)
val ReviewFrom: Money = Money.ofCents(200_000)
private val MinFee = 50L
private val MaxFee = 2_000L

/** One percent, rounded half up to the cent, between $0.50 and $20.00. */
def feeFor(amount: Money): Money =
  Money.ofCents(((amount.cents + 50) / 100).max(MinFee).min(MaxFee))

def parseRequest(
    sellerId: String,
    raw: RawPayoutRequest
): Either[PayoutRefused, PayoutRequest] = {
  val id = PayoutId.parse(raw.payoutId.getOrElse(""))
  val amount = Money.parse(raw.amount.getOrElse(""))
  val memo = Memo.parse(raw.memo.getOrElse(""))

  (id, amount, memo) match {
    case (Right(i), Right(a), Right(m)) =>
      Right(PayoutRequest(i, SellerId(sellerId), a, m))
    case _ =>
      Left(InvalidRequest(List(id, amount, memo).flatMap(_.left.toOption)))
  }
}

def decide(
    request: PayoutRequest,
    seller: Seller,
    usedThisMonth: Money,
    now: Instant
): Either[PayoutRefused, Payout.Opened] = {
  val amount = request.amount
  val limit = seller.tier.monthlyLimit

  for {
    _ <- ensure(
      seller.status == SellerStatus.ACTIVE,
      SellerSuspended(seller.id)
    )
    _ <- ensure(amount >= Minimum, BelowMinimum(Minimum, amount))
    _ <- ensure(
      amount <= seller.available,
      InsufficientBalance(seller.available, amount)
    )
    _ <- ensure(
      usedThisMonth + amount <= limit,
      MonthlyLimitExceeded(limit, usedThisMonth, amount)
    )
  } yield {
    val details = PayoutDetails(
      request.payoutId, seller.id, amount, feeFor(amount), request.memo, now
    )
    if (amount >= ReviewFrom) Payout.InReview(details)
    else Payout.Approved(details, now)
  }
}

private def ensure(
    ok: Boolean,
    refusal: => PayoutRefused
): Either[PayoutRefused, Unit] =
  if (ok) Right(()) else Left(refusal)

def settle(
    payout: Payout.Approved,
    outcome: BankOutcome,
    now: Instant
): Payout.Settled =
  outcome match {
    case BankOutcome.Accepted(reference) =>
      Payout.Paid(payout.details, payout.approvedAt, reference, now)
    case BankOutcome.Declined(code) =>
      Payout.Failed(payout.details, payout.approvedAt, code, now)
  }
