package fairground.labs.ch06;

import fairground.core.Money;
import fairground.core.Payout;
import fairground.core.PayoutRefused;
import fairground.core.PayoutRequest;
import fairground.core.Payouts;
import fairground.core.Result;
import fairground.core.Result.Err;
import fairground.core.Result.Ok;
import fairground.core.Seller;
import fairground.core.SellerId;
import java.time.Instant;
import java.util.Optional;

record WrapEverything(Store store) {
  Result<Exception, Optional<Seller>> findSeller(SellerId id) {
    try {
      return Result.ok(store.findSeller(id));
    } catch (Exception e) {
      return Result.err(e);
    }
  }

  Result<Exception, Money> usedThisMonth(SellerId id, Instant now) {
    try {
      return Result.ok(store.usedThisMonth(id, now));
    } catch (Exception e) {
      return Result.err(e);
    }
  }

  Result<Exception, Optional<Result<PayoutRefused, Payout.Opened>>> open(
      PayoutRequest request, Instant now) {
    return findSeller(request.sellerId()).flatMap(found -> {
      if (found.isEmpty()) return Result.ok(Optional.empty());
      return usedThisMonth(request.sellerId(), now).map(used ->
          Optional.of(Payouts.decide(request, found.get(), used, now)));
    });
  }

  String answer(PayoutRequest request, Instant now) {
    return switch (open(request, now)) {
      case Err(var e) -> "error " + e.getClass().getSimpleName();
      case Ok(var found) when found.isEmpty() -> "refused SellerNotFound";
      case Ok(var found) -> switch (found.get()) {
        case Err(var refused) -> "refused " + refused.getClass().getSimpleName();
        case Ok(var payout) -> "opened " + payout.getClass().getSimpleName();
      };
    };
  }
}
