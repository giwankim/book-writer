package fairground.labs.ch09

import fairground.domain.*
import fairground.labs.*

fun main() {
    val tomas = SELLERS.getValue(SellerId("S-1002"))
    fun opened(amount: String, idEnd: String): Payout.Opened =
        parseRequest("S-1002", rawRequest(amount, idEnd))
        .fold({ error("$it") }, { it })
        .let { decide(it, tomas, usd("0.00"), NOW) }
        .fold({ error("$it") }, { it })

    val inReview = opened("2500.00", "2500") as Payout.InReview
    val approved = opened("480.00", "0480") as Payout.Approved
    val accepted = BankOutcome.Accepted("BNK-000001")
    val declined = BankOutcome.Declined("ACCOUNT_CLOSED")

    println("from      function                  to")
    row("-", "decide(480.00)", approved)
    row("-", "decide(2500.00)", inReview)
    row("InReview", "approve", approve(inReview, NOW))
    row("InReview", "reject", reject(inReview, "duplicate invoice", NOW))
    row("Approved", "settle(Accepted)", settle(approved, accepted, NOW))
    row("Approved", "settle(Declined)", settle(approved, declined, NOW))
}

private fun row(from: String, function: String, to: Payout) =
    println("${from.padEnd(10)}${function.padEnd(26)}${to::class.simpleName}")
