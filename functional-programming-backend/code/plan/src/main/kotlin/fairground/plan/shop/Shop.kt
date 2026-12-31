package fairground.plan.shop

import arrow.core.Either
import fairground.domain.*
import java.time.Clock
import java.time.YearMonth
import java.time.ZoneOffset.UTC

interface Bank {
    fun openSession(): Either<BankUnavailable, String>
    fun transfer(
        session: String, payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome>
    fun closeSession(session: String)
}

/** Sellers and payouts in memory. No locks and no transactions: one thread at a time. */
class Store(sellers: List<Seller>, payouts: List<Payout> = emptyList()) {
    private val sellers = sellers.associateBy { it.id }.toMutableMap()
    private val payouts = payouts.associateBy { it.details.id }.toMutableMap()

    fun findSeller(id: SellerId): Seller? = sellers[id]
    fun findPayout(id: PayoutId): Payout? = payouts[id]
    fun save(seller: Seller) { sellers[seller.id] = seller }
    fun save(payout: Payout) { payouts[payout.details.id] = payout }

    fun usedIn(month: YearMonth, id: SellerId): Money = payouts.values
        .filter { it.details.sellerId == id }
        .filter { YearMonth.from(it.details.requestedAt.atZone(UTC)) == month }
        .filter { it !is Payout.Rejected && it !is Payout.Failed }
        .fold(Money.ofCents(0)) { sum, payout -> sum + payout.details.amount }
}

interface HasStore { val store: Store; val clock: Clock }
interface HasBank { val bank: Bank }

/** Everything the workflow needs. */
class Shop(
    override val store: Store,
    override val bank: Bank,
    override val clock: Clock,
) : HasStore, HasBank
