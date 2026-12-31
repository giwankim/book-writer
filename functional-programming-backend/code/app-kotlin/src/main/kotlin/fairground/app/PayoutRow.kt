package fairground.app

import arrow.core.getOrElse
import fairground.domain.Memo
import fairground.domain.Money
import fairground.domain.Payout
import fairground.domain.PayoutDetails
import fairground.domain.PayoutId
import fairground.domain.SellerId
import java.time.Instant
import java.util.UUID

/** A row of the payouts table. The status decides which columns are set. */
data class PayoutRow(
    val id: UUID,
    val sellerId: String,
    val status: String,
    val amountCents: Long,
    val feeCents: Long,
    val memo: String,
    val requestedAt: Instant,
    val approvedAt: Instant? = null,
    val closedAt: Instant? = null,
    val bankReference: String? = null,
    val reason: String? = null,
)

fun PayoutRow.toPayout(): Payout {
    val details = PayoutDetails(
        id = PayoutId(id),
        sellerId = SellerId(sellerId),
        amount = Money.ofCents(amountCents),
        fee = Money.ofCents(feeCents),
        memo = Memo.parse(memo).getOrElse { error("payout $id: bad memo") },
        requestedAt = requestedAt,
    )
    fun <A : Any> needed(value: A?): A =
        checkNotNull(value) { "payout $id: $status, but a column is null" }

    return when (status) {
        "IN_REVIEW" -> Payout.InReview(details)
        "APPROVED" -> Payout.Approved(details, needed(approvedAt))
        "REJECTED" -> Payout.Rejected(
            details, needed(reason), needed(closedAt),
        )
        "PAID" -> Payout.Paid(
            details, needed(approvedAt),
            needed(bankReference), needed(closedAt),
        )
        "FAILED" -> Payout.Failed(
            details, needed(approvedAt),
            needed(reason), needed(closedAt),
        )
        else -> error("payout $id: unknown status $status")
    }
}

fun Payout.toRow(): PayoutRow {
    val row = PayoutRow(
        id = details.id.value,
        sellerId = details.sellerId.value,
        status = statusName,
        amountCents = details.amount.cents,
        feeCents = details.fee.cents,
        memo = details.memo.text,
        requestedAt = details.requestedAt,
    )
    return when (this) {
        is Payout.InReview -> row
        is Payout.Approved -> row.copy(approvedAt = approvedAt)
        is Payout.Rejected -> row.copy(reason = reason, closedAt = closedAt)
        is Payout.Paid -> row.copy(
            approvedAt = approvedAt,
            bankReference = bankReference,
            closedAt = closedAt,
        )
        is Payout.Failed -> row.copy(
            approvedAt = approvedAt, reason = code, closedAt = closedAt,
        )
    }
}

/** The name used in the database and in JSON. */
val Payout.statusName: String
    get() = when (this) {
        is Payout.InReview -> "IN_REVIEW"
        is Payout.Approved -> "APPROVED"
        is Payout.Rejected -> "REJECTED"
        is Payout.Paid -> "PAID"
        is Payout.Failed -> "FAILED"
    }
