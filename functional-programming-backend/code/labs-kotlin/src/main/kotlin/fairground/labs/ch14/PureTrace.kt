package fairground.labs.ch14

import fairground.domain.*
import fairground.labs.*

fun requestPayout(seller: Seller, amount: Money): Seller = openPayout(seller, amount)

fun openPayout(seller: Seller, amount: Money): Seller = reserveBalance(seller, amount)

/** Nobody checked the balance, so this throws. */
fun reserveBalance(seller: Seller, amount: Money): Seller = seller.reserve(amount)

fun main() {
    requestPayout(SELLERS.getValue(SellerId("S-1004")), usd("480.00"))
}
