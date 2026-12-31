package fairground.labs.ch07

import arrow.core.Either
import arrow.core.raise.either
import fairground.domain.*

/** Chained: the second check runs only if the first one passed. */
fun parseChained(
    sellerId: String, raw: RawPayoutRequest,
): Either<FieldError, PayoutRequest> =
    either {
        val id = PayoutId.parse(raw.payoutId.orEmpty()).bind()
        val amount = Money.parse(raw.amount.orEmpty()).bind()
        val memo = Memo.parse(raw.memo.orEmpty()).bind()
        PayoutRequest(id, SellerId(sellerId), amount, memo)
    }

fun main() {
    val raw = RawPayoutRequest(payoutId = "nope", amount = "4.8.0", memo = " ")

    println("--- chained with bind")
    parseChained("S-1002", raw).onLeft { println(it) }

    println()
    println("--- combined with zipOrAccumulate (parseRequest)")
    parseRequest("S-1002", raw).onLeft { refused -> refused.errors.forEach(::println) }
}
