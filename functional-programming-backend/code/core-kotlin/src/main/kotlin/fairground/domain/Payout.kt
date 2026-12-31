package fairground.domain

import java.time.Instant

data class RawPayoutRequest(val payoutId: String?, val amount: String?, val memo: String?)

data class PayoutRequest(
    val payoutId: PayoutId,
    val sellerId: SellerId,
    val amount: Money,
    val memo: Memo,
)

data class PayoutDetails(
    val id: PayoutId,
    val sellerId: SellerId,
    val amount: Money,
    val fee: Money,
    val memo: Memo,
    val requestedAt: Instant,
) {
    val net: Money get() = amount - fee
}

sealed interface Payout {
    val details: PayoutDetails

    /** What a decision can produce. */
    sealed interface Opened : Payout
    /** What a bank's answer can produce. */
    sealed interface Settled : Payout

    data class InReview(override val details: PayoutDetails) : Opened

    data class Approved(override val details: PayoutDetails, val approvedAt: Instant) : Opened

    data class Rejected(
        override val details: PayoutDetails,
        val reason: String,
        val closedAt: Instant,
    ) : Payout

    data class Paid(
        override val details: PayoutDetails,
        val approvedAt: Instant,
        val bankReference: String,
        val closedAt: Instant,
    ) : Settled

    data class Failed(
        override val details: PayoutDetails,
        val approvedAt: Instant,
        val code: String,
        val closedAt: Instant,
    ) : Settled
}

sealed interface BankOutcome {
    data class Accepted(val reference: String) : BankOutcome
    data class Declined(val code: String) : BankOutcome
}

/** We do not know what the bank did. */
data class BankUnavailable(val reason: String)
