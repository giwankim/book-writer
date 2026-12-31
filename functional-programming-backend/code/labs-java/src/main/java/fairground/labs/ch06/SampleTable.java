package fairground.labs.ch06;

import fairground.core.Memo;
import fairground.core.Money;
import fairground.core.Payout;
import fairground.core.PayoutId;
import fairground.core.PayoutRefused;
import fairground.core.PayoutRefused.BelowMinimum;
import fairground.core.PayoutRefused.InsufficientBalance;
import fairground.core.PayoutRefused.InvalidRequest;
import fairground.core.PayoutRefused.MonthlyLimitExceeded;
import fairground.core.PayoutRefused.PayoutIdReused;
import fairground.core.PayoutRefused.SellerNotFound;
import fairground.core.PayoutRefused.SellerSuspended;
import fairground.core.PayoutRequest;
import fairground.core.Payouts;
import fairground.core.Result;
import fairground.core.Seller;
import fairground.core.SellerId;
import fairground.core.SellerStatus;
import fairground.core.Tier;
import java.time.Instant;
import java.util.UUID;

public final class SampleTable {
  static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  static final Money ZERO = Money.ofCents(0);

  static final Seller INES = seller("S-1001", "Ines Moreau Ceramics",
      SellerStatus.ACTIVE, Tier.STARTER, 124_000);
  static final Seller TOMAS = seller("S-1002", "Tomas Okafor Prints",
      SellerStatus.ACTIVE, Tier.ESTABLISHED, 850_000);
  static final Seller JUNIPER = seller("S-1003", "Juniper Leatherworks",
      SellerStatus.SUSPENDED, Tier.STARTER, 30_000);
  static final Seller CANDLES = seller("S-1004", "Small Hours Candles",
      SellerStatus.ACTIVE, Tier.STARTER, 6_000);

  private static Seller seller(
      String id, String name, SellerStatus status, Tier tier, long cents) {
    return new Seller(new SellerId(id), name, status, tier, Money.ofCents(cents));
  }

  static PayoutRequest request(SellerId seller, long cents) {
    return new PayoutRequest(
        new PayoutId(UUID.fromString("00000000-0000-4000-8000-000000000480")),
        seller, Money.ofCents(cents), new Memo("December kiln fund"));
  }

  static String describe(Result<PayoutRefused, Payout.Opened> result) {
    return result.fold(
        refused -> "Err " + switch (refused) {
          case SellerSuspended(var id) -> "SellerSuspended(" + id.value() + ")";
          case BelowMinimum(var minimum, var requested) ->
              "BelowMinimum(%s, %s)".formatted(minimum, requested);
          case InsufficientBalance(var available, var requested) ->
              "InsufficientBalance(%s, %s)".formatted(available, requested);
          case MonthlyLimitExceeded(var limit, var used, var requested) ->
              "MonthlyLimitExceeded(%s, %s, %s)".formatted(limit, used, requested);
          case SellerNotFound(var id) -> "SellerNotFound(" + id.value() + ")";
          case PayoutIdReused(var id) -> "PayoutIdReused(" + id.value() + ")";
          case InvalidRequest(var errors) -> "InvalidRequest(" + errors + ")";
        },
        payout -> "Ok  " + payout.getClass().getSimpleName()
            + " fee=" + payout.details().fee() + " net=" + payout.details().net());
  }

  static void show(Seller seller, long cents, Money used) {
    var result = Payouts.decide(request(seller.id(), cents), seller, used, NOW);
    System.out.printf("%s  %7s  %s%n",
        seller.id().value(), Money.ofCents(cents), describe(result));
  }

  public static void main(String[] args) {
    show(INES, 48_000, Money.ofCents(470_000));
    show(TOMAS, 48_000, ZERO);
    show(JUNIPER, 48_000, ZERO);
    show(CANDLES, 48_000, ZERO);
    show(TOMAS, 250_000, ZERO);
    show(TOMAS, 500, ZERO);
  }
}
