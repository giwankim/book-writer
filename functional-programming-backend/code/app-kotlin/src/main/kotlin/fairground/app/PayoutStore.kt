package fairground.app

import fairground.domain.Money
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.Seller
import fairground.domain.SellerId
import java.time.Instant

/** Call these in a transaction. Lock the seller before any change. */
interface PayoutStore {
    fun lockSeller(id: SellerId): Seller?
    fun findPayout(id: PayoutId): Payout?
    fun usedSince(id: SellerId, from: Instant, until: Instant): Money
    fun insert(payout: Payout.Opened)
    fun update(payout: Payout)
    fun save(seller: Seller)
    fun stuckApproved(before: Instant): List<Payout.Approved>
}
