package fairground.app

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.nonEmptyListOf
import arrow.core.raise.either
import com.fasterxml.jackson.annotation.JsonInclude
import fairground.domain.FieldError
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.PayoutRefused.InvalidRequest
import fairground.domain.RawPayoutRequest
import fairground.domain.parseRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class PayoutController(
    private val requestPayout: RequestPayout,
    private val reviewPayout: ReviewPayout,
) {
    @PostMapping("/sellers/{sellerId}/payouts")
    suspend fun request(
        @PathVariable sellerId: String,
        @RequestBody body: RawPayoutRequest,
    ): ResponseEntity<*> =
        parseRequest(sellerId, body)
            .flatMap { request -> requestPayout(request) }
            .fold({ it.toResponse() }, { it.toResponse() })

    @PostMapping("/payouts/{payoutId}/review")
    suspend fun review(
        @PathVariable payoutId: String,
        @RequestBody body: RawReview,
    ): ResponseEntity<*> {
        val (id, review) = parseReview(payoutId, body)
            .getOrElse { return it.toResponse() }
        return reviewPayout(id, review).fold(
            { it.toResponse() },
            { ResponseEntity.ok(it.toJson()) },
        )
    }
}

data class RawReview(val approve: Boolean?, val reason: String?)

fun parseReview(
    payoutId: String,
    raw: RawReview,
): Either<InvalidRequest, Pair<PayoutId, Review>> = either {
    val id = PayoutId.parse(payoutId)
        .mapLeft { InvalidRequest(nonEmptyListOf(it)) }.bind()
    val reason = raw.reason.orEmpty()
    when {
        raw.approve == null -> raise(invalid("approve", "missing"))
        raw.approve -> id to Review.Approve
        reason.isBlank() -> raise(invalid("reason", "blank"))
        else -> id to Review.Reject(reason)
    }
}

private fun invalid(field: String, code: String) =
    InvalidRequest(nonEmptyListOf(FieldError(field, code)))

/** A new payout is 201 once the bank has answered, 202 until then. */
private fun Receipt.toResponse(): ResponseEntity<PayoutJson> {
    val status = when {
        !isNew -> HttpStatus.OK
        payout is Payout.Settled -> HttpStatus.CREATED
        else -> HttpStatus.ACCEPTED
    }
    return ResponseEntity.status(status).body(payout.toJson())
}

@JsonInclude(JsonInclude.Include.NON_NULL)
data class PayoutJson(
    val payoutId: String,
    val sellerId: String,
    val status: String,
    val amount: String,
    val fee: String,
    val net: String,
    val bankReference: String?,
)

private fun Payout.toJson() = PayoutJson(
    payoutId = details.id.toString(),
    sellerId = details.sellerId.toString(),
    status = statusName,
    amount = details.amount.toString(),
    fee = details.fee.toString(),
    net = details.net.toString(),
    bankReference = (this as? Payout.Paid)?.bankReference,
)
