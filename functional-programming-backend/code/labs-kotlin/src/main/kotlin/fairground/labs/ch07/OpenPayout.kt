package fairground.labs.ch07

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import fairground.domain.*
import fairground.labs.*
import java.time.Instant

fun findSeller(id: SellerId): Either<PayoutRefused, Seller> =
    either {
        ensureNotNull(SELLERS[id]) { PayoutRefused.SellerNotFound(id) }
    }

/** Each step needs an earlier result, so each flatMap sits inside the last. */
fun openNested(
    sellerId: String, raw: RawPayoutRequest, now: Instant,
): Either<PayoutRefused, Payout.Opened> =
    parseRequest(sellerId, raw).flatMap { request ->
        findSeller(request.sellerId).flatMap { seller ->
            decide(request, seller, usedThisMonth(seller.id), now)
        }
    }

/** The same steps in the same order. */
fun open(
    sellerId: String, raw: RawPayoutRequest, now: Instant,
): Either<PayoutRefused, Payout.Opened> = either {
    val request = parseRequest(sellerId, raw).bind()
    val seller = findSeller(request.sellerId).bind()
    decide(request, seller, usedThisMonth(seller.id), now).bind()
}

/** decide's first three rules, with a line printed after each one that passes. */
fun checkAloud(
    amount: Money, seller: Seller,
): Either<PayoutRefused, Money> = either {
    ensure(seller.status == SellerStatus.ACTIVE) {
        PayoutRefused.SellerSuspended(seller.id)
    }
    println("  active")
    ensure(amount >= MINIMUM) {
        PayoutRefused.BelowMinimum(MINIMUM, amount)
    }
    println("  at least $MINIMUM")
    ensure(amount <= seller.available) {
        PayoutRefused.InsufficientBalance(seller.available, amount)
    }
    println("  covered by the balance")
    amount
}

fun main() {
    println("--- open: every sample seller asks for 480.00")
    for (id in listOf("S-1001", "S-1002", "S-1003", "S-1004", "S-9999")) {
        val result = open(id, rawRequest("480.00"), NOW)
        check(result == openNested(id, rawRequest("480.00"), NOW))
        println("$id  ${result.fold({ it.toString() }, ::describe)}")
    }
    println("(openNested gave the same five answers)")

    println()
    println("--- open: S-1002 asks for other amounts")
    for ((amount, idEnd) in listOf("2500.00" to "2500", "5.00" to "0005")) {
        val result = open("S-1002", rawRequest(amount, idEnd), NOW)
        println("$amount  ${result.fold({ it.toString() }, ::describe)}")
    }

    println()
    println("--- checkAloud: what runs after a rule says no")
    for (id in listOf("S-1002", "S-1004", "S-1003")) {
        println("$id asks for 480.00")
        println("  = ${checkAloud(usd("480.00"), SELLERS.getValue(SellerId(id)))}")
    }
}

private fun describe(payout: Payout.Opened): String {
    val name = when (payout) {
        is Payout.InReview -> "InReview"
        is Payout.Approved -> "Approved"
    }
    return "$name, fee ${payout.details.fee}, net ${payout.details.net}"
}
