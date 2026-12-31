package fairground.app

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.approve
import fairground.domain.reject
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Service

sealed interface Review {
    data object Approve : Review
    data class Reject(val reason: String) : Review
}

sealed interface ReviewRefused {
    data class PayoutNotFound(val payoutId: PayoutId) : ReviewRefused
    data class NotInReview(val payout: Payout) : ReviewRefused
}

@Service
class ReviewPayout(
    private val tx: Tx,
    private val store: PayoutStore,
    private val sendPayout: SendPayout,
    private val clock: Clock,
) {
    suspend operator fun invoke(
        id: PayoutId,
        review: Review,
    ): Either<ReviewRefused, Payout> = either {
        val reviewed = withContext(Dispatchers.IO) {
            tx.either { record(id, review) }
        }.bind()
        if (reviewed is Payout.Approved) sendPayout(reviewed)
        else reviewed
    }

    private fun record(
        id: PayoutId,
        review: Review,
    ): Either<ReviewRefused, Payout> = either {
        // The payout names the seller, so look, lock, and look again.
        val found = ensureNotNull(store.findPayout(id)) {
            ReviewRefused.PayoutNotFound(id)
        }
        val seller = checkNotNull(store.lockSeller(found.details.sellerId))
        val payout = checkNotNull(store.findPayout(id))
        ensure(payout is Payout.InReview) {
            ReviewRefused.NotInReview(payout)
        }
        val now = clock.instant()

        when (review) {
            is Review.Approve -> approve(payout, now).also(store::update)
            is Review.Reject -> {
                store.save(seller.release(payout.details.amount))
                reject(payout, review.reason, now).also(store::update)
            }
        }
    }
}
