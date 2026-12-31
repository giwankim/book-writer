package fairground.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SampleSellersTest {
  static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  static final Money ZERO = Money.ofCents(0);
  static final Seller INES = new Seller(new SellerId("S-1001"), "Ines Moreau Ceramics",
      SellerStatus.ACTIVE, Tier.STARTER, Money.ofCents(124_000));
  static final Seller TOMAS = new Seller(new SellerId("S-1002"), "Tomas Okafor Prints",
      SellerStatus.ACTIVE, Tier.ESTABLISHED, Money.ofCents(850_000));
  static final Seller JUNIPER = new Seller(new SellerId("S-1003"), "Juniper Leatherworks",
      SellerStatus.SUSPENDED, Tier.STARTER, Money.ofCents(30_000));
  static final Seller CANDLES = new Seller(new SellerId("S-1004"), "Small Hours Candles",
      SellerStatus.ACTIVE, Tier.STARTER, Money.ofCents(6_000));

  static PayoutRequest request(Seller seller, long cents) {
    return new PayoutRequest(
        new PayoutId(UUID.fromString("00000000-0000-4000-8000-000000000480")),
        seller.id(), Money.ofCents(cents), new Memo("December kiln fund"));
  }

  @Test void overTheMonthlyLimit() {
    assertEquals(
        Result.err(new PayoutRefused.MonthlyLimitExceeded(
            Money.ofCents(500_000), Money.ofCents(470_000), Money.ofCents(48_000))),
        Payouts.decide(request(INES, 48_000), INES, Money.ofCents(470_000), NOW));
  }

  @Test void suspended() {
    assertEquals(Result.err(new PayoutRefused.SellerSuspended(JUNIPER.id())),
        Payouts.decide(request(JUNIPER, 48_000), JUNIPER, ZERO, NOW));
  }

  @Test void notEnoughBalance() {
    assertEquals(Result.err(new PayoutRefused.InsufficientBalance(CANDLES.available(), Money.ofCents(48_000))),
        Payouts.decide(request(CANDLES, 48_000), CANDLES, ZERO, NOW));
  }

  @Test void belowTheMinimum() {
    assertEquals(Result.err(new PayoutRefused.BelowMinimum(Money.ofCents(1_000), Money.ofCents(500))),
        Payouts.decide(request(TOMAS, 500), TOMAS, ZERO, NOW));
  }

  @Test void approvedAtOnce() {
    var ok = assertInstanceOf(Result.Ok.class, Payouts.decide(request(TOMAS, 48_000), TOMAS, ZERO, NOW));
    var payout = assertInstanceOf(Payout.Approved.class, ok.value());
    assertEquals(Money.ofCents(480), payout.details().fee());
    assertEquals(Money.ofCents(47_520), payout.details().net());
  }

  @Test void largePayoutsWaitForReview() {
    var ok = assertInstanceOf(Result.Ok.class, Payouts.decide(request(TOMAS, 250_000), TOMAS, ZERO, NOW));
    assertInstanceOf(Payout.InReview.class, ok.value());
  }

  @Test void aMalformedRequestReportsEveryField() {
    assertEquals(
        Result.err(new PayoutRefused.InvalidRequest(List.of(
            new FieldError("payoutId", "not-a-uuid"),
            new FieldError("amount", "not-a-decimal"),
            new FieldError("memo", "blank")))),
        Payouts.parseRequest("S-1002", new RawPayoutRequest("nope", "4.8.0", " ")));
  }
}
