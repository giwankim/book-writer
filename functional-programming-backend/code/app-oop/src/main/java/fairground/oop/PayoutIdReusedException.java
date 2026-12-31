package fairground.oop;

import java.util.UUID;

public class PayoutIdReusedException extends RuntimeException {
  public final UUID payoutId;

  public PayoutIdReusedException(UUID payoutId) {
    super("payout id reused: " + payoutId);
    this.payoutId = payoutId;
  }
}
