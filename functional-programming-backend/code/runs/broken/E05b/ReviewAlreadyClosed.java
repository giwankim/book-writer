import fairground.core.Payout;
import fairground.core.PayoutDetails;
import java.time.Instant;

class ReviewAlreadyClosed {
  Payout inReview(PayoutDetails details, Instant now) {
    return new Payout.InReview(details, now);
  }
}
