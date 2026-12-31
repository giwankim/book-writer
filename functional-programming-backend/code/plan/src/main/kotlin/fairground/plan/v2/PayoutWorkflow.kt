package fairground.plan.v2

import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import arrow.core.right
import fairground.domain.*
import fairground.plan.shop.HasBank
import fairground.plan.shop.HasStore
import fairground.plan.shop.Shop
import java.time.YearMonth
import java.time.ZoneOffset.UTC

fun requestPayout(
    request: PayoutRequest,
): Plan<Shop, PayoutRefused, Payout> =
    findSeller(request.sellerId).flatMap { seller ->
        findSame(request).flatMap { existing ->
            if (existing != null) Plan.succeed(existing)
            else open(request, seller).flatMap(::sendIfApproved)
        }
    }

fun findSeller(
    id: SellerId,
): Plan<HasStore, PayoutRefused, Seller> = Plan { env ->
    either {
        ensureNotNull(env.store.findSeller(id)) {
            PayoutRefused.SellerNotFound(id)
        }
    }
}

fun findSame(
    request: PayoutRequest,
): Plan<HasStore, PayoutRefused, Payout?> = Plan { env ->
    either {
        val existing = env.store.findPayout(request.payoutId)
        ensure(existing == null || existing.isFor(request)) {
            PayoutRefused.PayoutIdReused(request.payoutId)
        }
        existing
    }
}

fun open(
    request: PayoutRequest, seller: Seller,
): Plan<HasStore, PayoutRefused, Payout.Opened> = Plan { env ->
    val now = env.clock.instant()
    val month = YearMonth.from(now.atZone(UTC))
    val used = env.store.usedIn(month, seller.id)
    decide(request, seller, used, now).onRight { payout ->
        env.store.save(payout)
        env.store.save(seller.reserve(payout.details.amount))
    }
}

fun sendIfApproved(
    payout: Payout.Opened,
): Plan<Shop, Nothing, Payout> = when (payout) {
    is Payout.InReview -> Plan.succeed(payout)
    is Payout.Approved -> send(payout)
        .retry(3)
        .flatMap { outcome -> close(payout, outcome) }
        .catchAll { Plan.succeed(payout) }
}

/** One session for each attempt, closed whatever happens. */
fun send(
    payout: Payout.Approved,
): Plan<HasBank, BankUnavailable, BankOutcome> = bracket(
    acquire = Plan { env: HasBank -> env.bank.openSession() },
    release = { session ->
        Plan { env -> env.bank.closeSession(session).right() }
    },
    use = { session ->
        Plan { env -> env.bank.transfer(session, payout) }
    },
)

fun close(
    payout: Payout.Approved, outcome: BankOutcome,
): Plan<HasStore, Nothing, Payout> =
    Plan { env ->
        val settled = settle(payout, outcome, env.clock.instant())
        env.store.save(settled)
        if (settled is Payout.Failed) {
            val seller = env.store.findSeller(settled.details.sellerId)!!
            env.store.save(seller.release(settled.details.amount))
        }
        settled.right()
    }

private fun Payout.isFor(request: PayoutRequest) =
    details.sellerId == request.sellerId &&
        details.amount == request.amount && details.memo == request.memo
