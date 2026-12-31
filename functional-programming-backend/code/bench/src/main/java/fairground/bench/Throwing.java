package fairground.bench;

import fairground.core.Money;
import fairground.core.Payout;
import fairground.core.PayoutDetails;
import fairground.core.PayoutRequest;
import fairground.core.Payouts;
import fairground.core.Seller;
import fairground.core.SellerStatus;
import java.time.Instant;

/** Payouts.decide written with exceptions. */
public final class Throwing {
  public static final class Refused extends RuntimeException {
    public Refused(String message) { super(message); }
  }

  public static Payout.Opened decide(PayoutRequest request, Seller seller, Money used, Instant now) {
    Money amount = request.amount();
    if (seller.status() != SellerStatus.ACTIVE) throw new Refused("suspended");
    if (amount.compareTo(Payouts.MINIMUM) < 0) throw new Refused("below minimum");
    if (amount.compareTo(seller.available()) > 0) throw new Refused("balance");
    if (used.plus(amount).compareTo(seller.tier().monthlyLimit()) > 0) throw new Refused("limit");
    var details = new PayoutDetails(
        request.payoutId(), seller.id(), amount, Payouts.feeFor(amount), request.memo(), now);
    return amount.compareTo(Payouts.REVIEW_FROM) >= 0
        ? new Payout.InReview(details)
        : new Payout.Approved(details, now);
  }

  /** The same call from the bottom of a deeper stack, as in a real web request. */
  public static Payout.Opened decideAt(int depth, PayoutRequest r, Seller s, Money u, Instant n) {
    return depth == 0 ? decide(r, s, u, n) : decideAt(depth - 1, r, s, u, n);
  }
}
