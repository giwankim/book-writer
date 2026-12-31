package fairground.app.runs

import arrow.core.right
import fairground.app.BankClient
import fairground.app.INES
import fairground.app.PayoutStore
import fairground.app.request
import fairground.app.toSeller
import fairground.domain.BankOutcome
import fairground.domain.Money
import fairground.domain.PayoutRequest
import fairground.domain.Seller
import fairground.domain.SellerId
import java.time.Instant
import java.util.concurrent.BrokenBarrierException
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit.MILLISECONDS
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.springframework.dao.DuplicateKeyException

/** BROKEN ON PURPOSE: reads the seller without locking the row. */
class UnlockedStore(private val store: PayoutStore) : PayoutStore by store {
    override fun lockSeller(id: SellerId): Seller? =
        Database.jdbc.sql("select * from sellers where id = ?").param(id.value)
            .query { row, _ -> row.toSeller() }.optional().orElse(null)
}

/** Holds each request after its reads, up to 500 ms, until the other has read too. */
class MeetingStore(private val store: PayoutStore) : PayoutStore by store {
    private val bothHaveRead = CyclicBarrier(2)

    override fun usedSince(id: SellerId, from: Instant, until: Instant): Money =
        store.usedSince(id, from, until).also {
            try {
                bothHaveRead.await(500, MILLISECONDS)
            } catch (_: TimeoutException) {
            } catch (_: BrokenBarrierException) {
            }
        }
}

val alwaysAccepts = BankClient { BankOutcome.Accepted("BNK-000001").right() }

fun main() = with(Database) {
    fun together(store: PayoutStore, vararg requests: PayoutRequest) = runBlocking {
        reset()
        val requestPayout = requestPayout(MeetingStore(store), alwaysAccepts)
        requests.map { request ->
            async {
                try {
                    requestPayout(request).fold(
                        { "refused   $it" },
                        {
                            val how = if (it.isNew) "created " else "found   "
                            "$how  ${it.payout::class.simpleName}"
                        },
                    )
                } catch (e: DuplicateKeyException) {
                    "exception ${e::class.simpleName}"
                }
            }
        }.awaitAll().sorted().forEach(::println)
        val used = jdbc.sql("""select sum(amount_cents) from payouts
            where seller_id = 'S-1001' and status not in ('REJECTED', 'FAILED')""")
            .query(Long::class.java).single()
        println("used ${Money.ofCents(used)} of 5000.00, balance ${balance("S-1001")}")
    }
    val a = request(INES, "300.00", "0301")
    val b = request(INES, "300.00", "0302")

    println("S-1001 before: used 4700.00 of 5000.00, balance 1240.00")
    title("Two payouts of 300.00 at once, no lock")
    together(UnlockedStore(store), a, b)
    title("Two payouts of 300.00 at once, select ... for update")
    together(store, a, b)
    title("The same payoutId twice at once, no lock")
    together(UnlockedStore(store), a, a)
    title("The same payoutId twice at once, select ... for update")
    together(store, a, a)
    close()
}
