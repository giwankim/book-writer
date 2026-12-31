package fairground.app

import arrow.core.left
import arrow.core.right
import fairground.domain.Payout
import fairground.domain.PayoutDetails
import fairground.domain.PayoutRefused.MonthlyLimitExceeded
import fairground.domain.decide
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class DecideTest : FunSpec({
    test("a payout over the monthly limit is refused") {
        decide(request(INES, "480.00"), INES, usd("4700.00"), NOW) shouldBe
            MonthlyLimitExceeded(usd("5000.00"), usd("4700.00"), usd("480.00")).left()
    }

    test("an ordinary payout is approved, with its fee") {
        val request = request(TOMAS, "480.00")
        val details = PayoutDetails(request.payoutId, TOMAS.id, usd("480.00"),
            fee = usd("4.80"), request.memo, NOW)
        decide(request, TOMAS, usd("0"), NOW) shouldBe
            Payout.Approved(details, NOW).right()
    }

    test("a large payout waits for review") {
        decide(request(TOMAS, "2500.00"), TOMAS, usd("0"), NOW).getOrNull()
            .shouldBeInstanceOf<Payout.InReview>()
    }
})
