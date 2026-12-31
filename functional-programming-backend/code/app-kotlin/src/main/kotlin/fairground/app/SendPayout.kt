package fairground.app

import arrow.core.getOrElse
import fairground.domain.BankOutcome
import fairground.domain.Payout
import fairground.domain.settle
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/** Sends an approved payout and records the answer, if there is one. */
@Service
class SendPayout(
    private val tx: Tx,
    private val store: PayoutStore,
    private val bank: BankClient,
    private val clock: Clock,
) {
    suspend operator fun invoke(payout: Payout.Approved): Payout {
        val outcome = bank.send(payout).getOrElse { unavailable ->
            val id = payout.details.id
            log.warn("{} stays approved: {}", id, unavailable.reason)
            return payout
        }
        return withContext(Dispatchers.IO) {
            tx.execute { record(payout, outcome) }
        }
    }

    private fun record(
        sent: Payout.Approved,
        outcome: BankOutcome,
    ): Payout {
        val seller = checkNotNull(store.lockSeller(sent.details.sellerId))
        val current = checkNotNull(store.findPayout(sent.details.id))
        if (current !is Payout.Approved) return current   // already closed

        val settled = settle(current, outcome, clock.instant())
        store.update(settled)
        if (settled is Payout.Failed)
            store.save(seller.release(settled.details.amount))
        return settled
    }

    private companion object {
        private val log = LoggerFactory.getLogger(SendPayout::class.java)
    }
}
