package fairground.labs.ch07;

import static fairground.core.Payouts.decide;
import static fairground.core.Payouts.parseRequest;

import fairground.core.*;
import java.time.Instant;
import java.util.Map;

/** Three steps that can fail, where the last one needs what the first two found. */
public class OpenNested {
  static final Map<SellerId, Seller> SELLERS = Map.of(
      new SellerId("S-1002"), new Seller(new SellerId("S-1002"), "Tomas Okafor Prints",
          SellerStatus.ACTIVE, Tier.ESTABLISHED, Money.ofCents(850_000)),
      new SellerId("S-1004"), new Seller(new SellerId("S-1004"), "Small Hours Candles",
          SellerStatus.ACTIVE, Tier.STARTER, Money.ofCents(6_000)));

  static Result<PayoutRefused, Seller> findSeller(SellerId id) {
    var seller = SELLERS.get(id);
    return seller == null
        ? Result.err(new PayoutRefused.SellerNotFound(id))
        : Result.ok(seller);
  }

  static Result<PayoutRefused, Payout.Opened> open(
      String sellerId, RawPayoutRequest raw, Money used, Instant now) {
    return parseRequest(sellerId, raw).flatMap(request ->
        findSeller(request.sellerId()).flatMap(seller ->
            decide(request, seller, used, now)));
  }

  public static void main(String[] args) {
    var now = Instant.parse("2026-12-15T10:00:00Z");
    var raw = new RawPayoutRequest(
        "00000000-0000-4000-8000-000000000480", "480.00", "December kiln fund");
    for (var id : new String[] {"S-1002", "S-1004", "S-9999"}) {
      var result = open(id, raw, Money.ofCents(0), now);
      System.out.println(id + "  " + result.fold(
          Object::toString,
          payout -> payout.getClass().getSimpleName() + ", net " + payout.details().net()));
    }
  }
}
