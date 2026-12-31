package fairground.plan.trace

import fairground.domain.Money
import fairground.domain.Seller
import fairground.domain.SellerId
import fairground.plan.shop.ScriptedBank
import fairground.plan.shop.sampleShop
import fairground.plan.v2.Plan
import fairground.plan.v2.flatMap

fun requestPayout(seller: Seller, amount: Money): Plan<Any?, Nothing, Seller> =
    Plan.succeed(seller).flatMap { openPayout(it, amount) }

fun openPayout(seller: Seller, amount: Money): Plan<Any?, Nothing, Seller> =
    Plan.succeed(seller).flatMap { reserveBalance(it, amount) }

/** Nobody checked the balance, so running this throws. */
fun reserveBalance(seller: Seller, amount: Money): Plan<Any?, Nothing, Seller> =
    Plan.sync { seller.reserve(amount) }

fun main() {
    val candles = sampleShop(ScriptedBank()).store.findSeller(SellerId("S-1004"))!!
    requestPayout(candles, Money.ofCents(48_000)).run(Unit)
}
