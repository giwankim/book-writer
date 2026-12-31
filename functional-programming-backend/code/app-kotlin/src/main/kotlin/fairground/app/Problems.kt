package fairground.app

import fairground.domain.PayoutRefused
import java.net.URI
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CONFLICT
import org.springframework.http.HttpStatus.NOT_FOUND
import org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity

typealias Problem = ResponseEntity<ProblemDetail>

fun PayoutRefused.toResponse(): Problem = when (this) {
    is PayoutRefused.InvalidRequest ->
        problem(BAD_REQUEST, "Invalid request", "errors" to errors)
    is PayoutRefused.SellerNotFound ->
        problem(NOT_FOUND, "Seller not found", "sellerId" to "$sellerId")
    is PayoutRefused.PayoutIdReused ->
        problem(CONFLICT, "Payout id reused", "payoutId" to "$payoutId")
    is PayoutRefused.SellerSuspended ->
        problem(CONFLICT, "Seller suspended", "sellerId" to "$sellerId")
    is PayoutRefused.BelowMinimum ->
        problem(UNPROCESSABLE_CONTENT, "Below minimum",
            "minimum" to "$minimum", "requested" to "$requested")
    is PayoutRefused.InsufficientBalance ->
        problem(CONFLICT, "Insufficient balance",
            "available" to "$available", "requested" to "$requested")
    is PayoutRefused.MonthlyLimitExceeded ->
        problem(CONFLICT, "Monthly limit exceeded",
            "limit" to "$limit", "used" to "$used",
            "requested" to "$requested")
}

fun ReviewRefused.toResponse(): Problem = when (this) {
    is ReviewRefused.PayoutNotFound ->
        problem(NOT_FOUND, "Payout not found", "payoutId" to "$payoutId")
    is ReviewRefused.NotInReview ->
        problem(CONFLICT, "Not in review",
            "payoutId" to "${payout.details.id}",
            "payoutStatus" to payout.statusName)
}

/** The last part of `type` is the title in kebab case. */
private fun problem(
    status: HttpStatus,
    title: String,
    vararg details: Pair<String, Any>,
): Problem {
    val body = ProblemDetail.forStatus(status)
    body.type = URI("/problems/" + title.lowercase().replace(' ', '-'))
    body.title = title
    for ((name, value) in details) body.setProperty(name, value)
    return ResponseEntity.of(body).build()
}
