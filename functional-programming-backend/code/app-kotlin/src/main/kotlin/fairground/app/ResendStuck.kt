package fairground.app

import arrow.fx.coroutines.parMap
import fairground.domain.Payout
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Service

/** Sends unanswered payouts again. Returns how many it settled. */
@Service
class ResendStuck(
    private val tx: Tx,
    private val store: PayoutStore,
    private val sendPayout: SendPayout,
    private val clock: Clock,
) {
    suspend operator fun invoke(): Int {
        val before = clock.instant() - STUCK_AFTER
        val stuck = withContext(Dispatchers.IO) {
            tx.execute { store.stuckApproved(before) }
        }
        return stuck
            .parMap(concurrency = 3) { payout -> sendPayout(payout) }
            .count { it !is Payout.Approved }
    }

    private companion object {
        val STUCK_AFTER: Duration = Duration.ofMinutes(1)
    }
}
