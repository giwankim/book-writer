import fairground.core.Payout;
import fairground.core.PayoutDetails;
import java.time.Instant;

class NullStillFits {
  Payout paid(PayoutDetails details, Instant now) {
    return new Payout.Paid(details, now, null, now);
  }
}
