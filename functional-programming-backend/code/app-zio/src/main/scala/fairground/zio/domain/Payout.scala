package fairground.zio.domain

import java.time.Instant

/** What arrived over HTTP, before anyone has looked at it. */
final case class RawPayoutRequest(
    payoutId: Option[String],
    amount: Option[String],
    memo: Option[String]
)

final case class PayoutRequest(
    payoutId: PayoutId,
    sellerId: SellerId,
    amount: Money,
    memo: Memo
)

final case class PayoutDetails(
    id: PayoutId,
    sellerId: SellerId,
    amount: Money,
    fee: Money,
    memo: Memo,
    requestedAt: Instant
) {
  def net: Money = amount - fee
}

sealed trait Payout {
  def details: PayoutDetails
}

object Payout {

  /** What a decision can produce. */
  sealed trait Opened extends Payout

  /** What a bank's answer can produce. */
  sealed trait Settled extends Payout

  final case class InReview(details: PayoutDetails) extends Opened

  final case class Approved(details: PayoutDetails, approvedAt: Instant) extends Opened

  final case class Rejected(details: PayoutDetails, reason: String, closedAt: Instant)
      extends Payout

  final case class Paid(
      details: PayoutDetails,
      approvedAt: Instant,
      bankReference: String,
      closedAt: Instant
  ) extends Settled

  final case class Failed(
      details: PayoutDetails,
      approvedAt: Instant,
      code: String,
      closedAt: Instant
  ) extends Settled
}

enum BankOutcome {
  case Accepted(reference: String)
  case Declined(code: String)
}

/** We do not know what the bank did. */
final case class BankUnavailable(reason: String)
