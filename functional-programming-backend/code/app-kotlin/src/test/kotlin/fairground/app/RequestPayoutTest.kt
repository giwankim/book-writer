package fairground.app

import arrow.core.left
import fairground.domain.Payout
import fairground.domain.PayoutRefused.MonthlyLimitExceeded
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Clock
import java.time.ZoneOffset.UTC
import org.springframework.transaction.support.TransactionTemplate

class RequestPayoutTest : FunSpec({
    test("a payout over the monthly limit is refused") {
        val store = FakeStore(INES, used = usd("4700.00"))
        val bank = FakeBank()
        val transactions = FakeTransactions()

        requestPayout(store, bank, transactions)(request(INES, "480.00")) shouldBe
            MonthlyLimitExceeded(usd("5000.00"), usd("4700.00"), usd("480.00")).left()

        store.sellers[INES.id] shouldBe INES
        store.payouts.shouldBeEmpty()
        bank.sent.shouldBeEmpty()
        transactions.rollbacks shouldBe 1
    }

    test("an ordinary payout is approved, with its fee") {
        val store = FakeStore(TOMAS)
        val bank = FakeBank()

        val receipt = requestPayout(store, bank)(request(TOMAS, "480.00")).getOrNull()!!

        receipt.payout.shouldBeInstanceOf<Payout.Paid>()
        receipt.payout.details.fee shouldBe usd("4.80")
        bank.sent shouldHaveSize 1
        store.sellers[TOMAS.id] shouldBe TOMAS.copy(available = usd("8020.00"))
    }

    test("a large payout waits for review") {
        val store = FakeStore(TOMAS)
        val bank = FakeBank()

        val receipt = requestPayout(store, bank)(request(TOMAS, "2500.00")).getOrNull()!!

        receipt.payout.shouldBeInstanceOf<Payout.InReview>()
        bank.sent.shouldBeEmpty()
    }
})

fun requestPayout(
    store: PayoutStore,
    bank: BankClient,
    transactions: FakeTransactions = FakeTransactions(),
): RequestPayout {
    val clock = Clock.fixed(NOW, UTC)
    val tx = Tx(TransactionTemplate(transactions))
    return RequestPayout(tx, store, SendPayout(tx, store, bank, clock), clock)
}
