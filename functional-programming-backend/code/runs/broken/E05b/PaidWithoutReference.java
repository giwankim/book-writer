import fairground.core.Payout;
import fairground.core.PayoutDetails;
import java.time.Instant;

class PaidWithoutReference {
  Payout paid(PayoutDetails details, Instant now) {
    return new Payout.Paid(details, now, now);
  }
}
