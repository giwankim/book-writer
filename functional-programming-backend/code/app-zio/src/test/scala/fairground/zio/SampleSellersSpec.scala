package fairground.zio

import fairground.zio.domain.*
import fairground.zio.domain.PayoutRefused.*
import java.time.Instant
import zio.test.*

object Samples {
  val Now: Instant = Instant.parse("2026-12-15T10:00:00Z")

  def usd(text: String): Money = Money.parse(text).toOption.get

  val Ines = Seller(SellerId("S-1001"), "Ines Moreau Ceramics",
    SellerStatus.ACTIVE, Tier.STARTER, usd("1240.00"))
  val Tomas = Seller(SellerId("S-1002"), "Tomas Okafor Prints",
    SellerStatus.ACTIVE, Tier.ESTABLISHED, usd("8500.00"))
  val Juniper = Seller(SellerId("S-1003"), "Juniper Leatherworks",
    SellerStatus.SUSPENDED, Tier.STARTER, usd("300.00"))
  val Candles = Seller(SellerId("S-1004"), "Small Hours Candles",
    SellerStatus.ACTIVE, Tier.STARTER, usd("60.00"))

  def request(seller: Seller, amount: String, id: String = "0480"): PayoutRequest =
    parseRequest(seller.id.value, RawPayoutRequest(
      Some(s"00000000-0000-4000-8000-00000000$id"),
      Some(amount),
      Some("December kiln fund")
    )).toOption.get

  def approved(seller: Seller, amount: String, id: String = "0480"): Payout.Approved =
    decide(request(seller, amount, id), seller, usd("0"), Now) match {
      case Right(payout: Payout.Approved) => payout
      case other                          => sys.error(s"not approved: $other")
    }
}

object SampleSellersSpec extends ZIOSpecDefault {
  import Samples.*

  def spec = suite("sample sellers")(
    test("over the monthly limit") {
      assertTrue(decide(request(Ines, "480.00"), Ines, usd("4700.00"), Now) ==
        Left(MonthlyLimitExceeded(usd("5000.00"), usd("4700.00"), usd("480.00"))))
    },
    test("suspended") {
      assertTrue(decide(request(Juniper, "480.00"), Juniper, usd("0"), Now) ==
        Left(SellerSuspended(Juniper.id)))
    },
    test("not enough balance") {
      assertTrue(decide(request(Candles, "480.00"), Candles, usd("0"), Now) ==
        Left(InsufficientBalance(usd("60.00"), usd("480.00"))))
    },
    test("below the minimum") {
      assertTrue(decide(request(Tomas, "5.00"), Tomas, usd("0"), Now) ==
        Left(BelowMinimum(usd("10.00"), usd("5.00"))))
    },
    test("approved at once") {
      val details = approved(Tomas, "480.00").details
      assertTrue(details.fee == usd("4.80"), details.net == usd("475.20"))
    },
    test("large payouts wait for review") {
      val payout = decide(request(Tomas, "2500.00"), Tomas, usd("0"), Now)
      assertTrue(payout.exists(_.isInstanceOf[Payout.InReview]),
        payout.exists(_.details.net == usd("2480.00")))
    },
    test("a malformed request reports every field") {
      val raw = RawPayoutRequest(Some("nope"), Some("4.8.0"), Some(" "))
      assertTrue(parseRequest("S-1002", raw) == Left(InvalidRequest(List(
        FieldError("payoutId", "not-a-uuid"),
        FieldError("amount", "not-a-decimal"),
        FieldError("memo", "blank")
      ))))
    }
  )
}
