package fairground.app

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import fairground.domain.Money
import fairground.domain.Payout
import fairground.domain.PayoutRefused
import fairground.domain.PayoutRequest
import fairground.domain.SellerId
import fairground.domain.decide
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset.UTC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.stereotype.Service

/** The payout, and whether this request is the one that created it. */
data class Receipt(val payout: Payout, val isNew: Boolean)

@Service
class RequestPayout(
    private val tx: Tx,
    private val store: PayoutStore,
    private val sendPayout: SendPayout,
    private val clock: Clock,
) {
    suspend operator fun invoke(
        request: PayoutRequest,
    ): Either<PayoutRefused, Receipt> = either {
        val receipt = withContext(Dispatchers.IO) {
            tx.either { open(request) }
        }.bind()

        val payout = receipt.payout
        if (receipt.isNew && payout is Payout.Approved)
            receipt.copy(payout = sendPayout(payout))
        else receipt
    }

    private fun open(
        request: PayoutRequest,
    ): Either<PayoutRefused, Receipt> = either {
        // Gather. The seller's row stays locked until the commit.
        val seller = ensureNotNull(store.lockSeller(request.sellerId)) {
            PayoutRefused.SellerNotFound(request.sellerId)
        }
        val existing = store.findPayout(request.payoutId)
        if (existing != null) {
            ensure(existing.matches(request)) {
                PayoutRefused.PayoutIdReused(request.payoutId)
            }
            return@either Receipt(existing, isNew = false)
        }
        val now = clock.instant()
        val used = usedThisMonth(seller.id, now)

        // Decide.
        val opened = decide(request, seller, used, now).bind()

        // Save.
        store.insert(opened)
        store.save(seller.reserve(request.amount))
        Receipt(opened, isNew = true)
    }

    private fun usedThisMonth(seller: SellerId, now: Instant): Money {
        val month = YearMonth.from(now.atOffset(UTC))
        val next = month.plusMonths(1)
        return store.usedSince(seller, month.start(), next.start())
    }
}

private fun YearMonth.start(): Instant =
    atDay(1).atStartOfDay(UTC).toInstant()

private fun Payout.matches(request: PayoutRequest): Boolean =
    details.sellerId == request.sellerId &&
        details.amount == request.amount &&
        details.memo == request.memo
