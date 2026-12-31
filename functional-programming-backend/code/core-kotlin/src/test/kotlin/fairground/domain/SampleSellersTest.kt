package fairground.domain

import arrow.core.left
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.Instant

val NOW: Instant = Instant.parse("2026-12-15T10:00:00Z")
fun usd(text: String): Money = Money.parse(text).getOrNull()!!

val INES = Seller(SellerId("S-1001"), "Ines Moreau Ceramics", SellerStatus.ACTIVE, Tier.STARTER, usd("1240.00"))
val TOMAS = Seller(SellerId("S-1002"), "Tomas Okafor Prints", SellerStatus.ACTIVE, Tier.ESTABLISHED, usd("8500.00"))
val JUNIPER = Seller(SellerId("S-1003"), "Juniper Leatherworks", SellerStatus.SUSPENDED, Tier.STARTER, usd("300.00"))
val CANDLES = Seller(SellerId("S-1004"), "Small Hours Candles", SellerStatus.ACTIVE, Tier.STARTER, usd("60.00"))

fun request(seller: Seller, amount: String): PayoutRequest = parseRequest(
    seller.id.value,
    RawPayoutRequest("00000000-0000-4000-8000-000000000480", amount, "December kiln fund"),
).getOrNull()!!

class SampleSellersTest : FunSpec({
    test("over the monthly limit") {
        decide(request(INES, "480.00"), INES, usd("4700.00"), NOW) shouldBe
            PayoutRefused.MonthlyLimitExceeded(usd("5000.00"), usd("4700.00"), usd("480.00")).left()
    }
    test("suspended") {
        decide(request(JUNIPER, "480.00"), JUNIPER, usd("0"), NOW) shouldBe
            PayoutRefused.SellerSuspended(JUNIPER.id).left()
    }
    test("not enough balance") {
        decide(request(CANDLES, "480.00"), CANDLES, usd("0"), NOW) shouldBe
            PayoutRefused.InsufficientBalance(usd("60.00"), usd("480.00")).left()
    }
    test("below the minimum") {
        decide(request(TOMAS, "5.00"), TOMAS, usd("0"), NOW) shouldBe
            PayoutRefused.BelowMinimum(usd("10.00"), usd("5.00")).left()
    }
    test("approved at once") {
        val payout = decide(request(TOMAS, "480.00"), TOMAS, usd("0"), NOW).getOrNull()
        payout.shouldBeInstanceOf<Payout.Approved>()
        payout.details.fee shouldBe usd("4.80")
        payout.details.net shouldBe usd("475.20")
    }
    test("large payouts wait for review") {
        val payout = decide(request(TOMAS, "2500.00"), TOMAS, usd("0"), NOW).getOrNull()
        payout.shouldBeInstanceOf<Payout.InReview>()
        payout.details.net shouldBe usd("2480.00")
    }
    test("a malformed request reports every field") {
        parseRequest("S-1002", RawPayoutRequest("nope", "4.8.0", " ")).leftOrNull()?.errors?.toList() shouldBe listOf(
            FieldError("payoutId", "not-a-uuid"),
            FieldError("amount", "not-a-decimal"),
            FieldError("memo", "blank"),
        )
    }
})
