package fairground.app

import arrow.core.Either
import arrow.core.right
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Money
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.Seller
import fairground.domain.SellerId
import java.time.Instant
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.SimpleTransactionStatus

class FakeStore(
    vararg sellers: Seller,
    private val used: Money = usd("0"),
) : PayoutStore {
    val sellers = sellers.associateBy { it.id }.toMutableMap()
    val payouts = mutableMapOf<PayoutId, Payout>()

    override fun lockSeller(id: SellerId): Seller? = sellers[id]
    override fun findPayout(id: PayoutId): Payout? = payouts[id]
    override fun usedSince(id: SellerId, from: Instant, until: Instant): Money = used
    override fun insert(payout: Payout.Opened) { payouts[payout.details.id] = payout }
    override fun update(payout: Payout) { payouts[payout.details.id] = payout }
    override fun save(seller: Seller) { sellers[seller.id] = seller }
    override fun stuckApproved(before: Instant): List<Payout.Approved> =
        payouts.values.filterIsInstance<Payout.Approved>()
            .filter { it.approvedAt < before }
}

class FakeBank(
    private val answer: Either<BankUnavailable, BankOutcome> =
        BankOutcome.Accepted("BNK-000001").right(),
) : BankClient {
    val sent = mutableListOf<Payout.Approved>()

    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> {
        sent += payout
        return answer
    }
}

/** Counts how transactions end. It cannot undo what a fake store did. */
class FakeTransactions : PlatformTransactionManager {
    var commits = 0
    var rollbacks = 0

    override fun getTransaction(definition: TransactionDefinition?): TransactionStatus =
        SimpleTransactionStatus()
    override fun commit(status: TransactionStatus) {
        if (status.isRollbackOnly) rollbacks++ else commits++
    }
    override fun rollback(status: TransactionStatus) { rollbacks++ }
}
