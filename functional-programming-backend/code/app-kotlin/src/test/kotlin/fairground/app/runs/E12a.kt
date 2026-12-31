package fairground.app.runs

import arrow.core.Either
import arrow.core.left
import fairground.app.INES
import fairground.app.request
import fairground.app.usd
import fairground.domain.PayoutRefused
import fairground.domain.PayoutRefused.SellerSuspended
import fairground.domain.decide
import kotlinx.coroutines.runBlocking

fun main() = with(Database) {
    fun report(result: Any) = println("returned $result\nbalance  ${balance("S-1001")}")

    // Takes the money first and refuses afterwards. The app never does it this way round.
    fun writeThenRefuse(): Either<PayoutRefused, Unit> {
        val seller = store.lockSeller(INES.id)!!
        store.save(seller.reserve(usd("480.00")))
        return SellerSuspended(INES.id).left()
    }

    title("Write, then Left, in a plain transaction")
    reset()
    report(tx.execute { writeThenRefuse() })

    title("Write, then Left, in tx.either")
    reset()
    report(tx.either { writeThenRefuse() })

    title("Decide before writing, in a plain transaction")
    reset()
    report(tx.execute {
        val seller = store.lockSeller(INES.id)!!
        decide(request(INES, "480.00"), seller, usd("4700.00"), clock.instant())
            .onRight { store.save(seller.reserve(it.details.amount)) }
    })

    title("The request from Chapter 1, through RequestPayout")
    reset()
    report(runBlocking { requestPayout(store, Bank.client)(request(INES, "480.00")) })
    println("payouts  ${count("seller_id = 'S-1001'")} (the three samples)")
    close()
}
