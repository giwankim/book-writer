package fairground.app

import arrow.core.left
import arrow.core.right
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.PayoutRefused.PayoutIdReused
import fairground.domain.settle
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.ZoneOffset.UTC
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.springframework.transaction.support.TransactionTemplate

/** The paths around the bank that the sample requests do not take. */
class WorkflowTest : FunSpec({
    val clock = Clock.fixed(NOW, UTC)
    val tx = Tx(TransactionTemplate(FakeTransactions()))

    test("the same request again returns the same payout and sends nothing") {
        val store = FakeStore(TOMAS)
        val bank = FakeBank()
        val first = requestPayout(store, bank)(request(TOMAS, "480.00")).getOrNull()!!
        val again = requestPayout(store, bank)(request(TOMAS, "480.00")).getOrNull()!!

        again shouldBe first.copy(isNew = false)
        bank.sent shouldHaveSize 1
    }

    test("the same id with another amount is refused") {
        val store = FakeStore(TOMAS)
        val request = request(TOMAS, "480.00")
        requestPayout(store, FakeBank())(request)

        requestPayout(store, FakeBank())(request(TOMAS, "481.00")) shouldBe
            PayoutIdReused(request.payoutId).left()
    }

    test("no answer leaves the payout approved and the money reserved") {
        val store = FakeStore(TOMAS)
        val bank = FakeBank(BankUnavailable("HTTP 503").left())
        val receipt = requestPayout(store, bank)(request(TOMAS, "480.00")).getOrNull()!!

        receipt.payout.shouldBeInstanceOf<Payout.Approved>()
        store.sellers[TOMAS.id]!!.available shouldBe usd("8020.00")
    }

    test("a declined payout gives the money back") {
        val store = FakeStore(TOMAS)
        val bank = FakeBank(BankOutcome.Declined("ACCOUNT_CLOSED").right())
        val receipt = requestPayout(store, bank)(request(TOMAS, "480.00")).getOrNull()!!

        receipt.payout.shouldBeInstanceOf<Payout.Failed>()
        store.sellers[TOMAS.id] shouldBe TOMAS
    }

    test("a declined payout that someone else recorded is not refunded twice") {
        val store = FakeStore(TOMAS)
        val declined = BankOutcome.Declined("ACCOUNT_CLOSED")
        val bank = BankClient { payout ->
            store.update(settle(payout, declined, NOW))
            store.save(TOMAS)
            declined.right()
        }
        requestPayout(store, bank)(request(TOMAS, "480.00"))

        store.sellers[TOMAS.id] shouldBe TOMAS
    }

    test("cancelled between the commit and the bank: resendStuck finishes it") {
        lateinit var caller: Job
        val fake = FakeStore(TOMAS)
        val store = object : PayoutStore by fake {
            override fun insert(payout: Payout.Opened) {
                fake.insert(payout)
                caller.cancel()
            }
        }
        val bank = FakeBank()
        coroutineScope {
            caller = launch(start = CoroutineStart.LAZY) {
                requestPayout(store, bank)(request(TOMAS, "480.00"))
            }
            caller.join()
        }
        fake.payouts.values.single().shouldBeInstanceOf<Payout.Approved>()
        bank.sent.shouldBeEmpty()

        val later = Clock.fixed(NOW.plusSeconds(61), UTC)
        ResendStuck(tx, store, SendPayout(tx, store, bank, later), later)() shouldBe 1
        fake.payouts.values.single().shouldBeInstanceOf<Payout.Paid>()
    }

    test("a rejected review gives the money back, once") {
        val store = FakeStore(TOMAS)
        val opened = requestPayout(store, FakeBank())(request(TOMAS, "2500.00"))
        val id: PayoutId = opened.getOrNull()!!.payout.details.id
        val sendPayout = SendPayout(tx, store, FakeBank(), clock)
        val review = ReviewPayout(tx, store, sendPayout, clock)

        review(id, Review.Reject("no invoice")).getOrNull()
            .shouldBeInstanceOf<Payout.Rejected>()
        store.sellers[TOMAS.id] shouldBe TOMAS
        review(id, Review.Approve).leftOrNull()
            .shouldBeInstanceOf<ReviewRefused.NotInReview>()
    }
})
