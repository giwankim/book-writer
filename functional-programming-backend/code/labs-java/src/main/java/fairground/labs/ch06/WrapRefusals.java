package fairground.labs.ch06;

import fairground.core.Payout;
import fairground.core.PayoutRefused;
import fairground.core.PayoutRequest;
import fairground.core.Payouts;
import fairground.core.Result;
import fairground.core.Result.Err;
import fairground.core.Result.Ok;
import java.time.Instant;

record WrapRefusals(Store store) {
  Result<PayoutRefused, Payout.Opened> open(PayoutRequest request, Instant now) {
    var seller = store.findSeller(request.sellerId());
    if (seller.isEmpty())
      return Result.err(new PayoutRefused.SellerNotFound(request.sellerId()));
    var used = store.usedThisMonth(request.sellerId(), now);
    return Payouts.decide(request, seller.get(), used, now);
  }

  String answer(PayoutRequest request, Instant now) {
    return switch (open(request, now)) {
      case Err(var refused) -> "refused " + refused.getClass().getSimpleName();
      case Ok(var payout) -> "opened " + payout.getClass().getSimpleName();
    };
  }
}
