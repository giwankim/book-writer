package fairground.oop;

import org.springframework.stereotype.Component;

/** One percent, rounded half up to the cent, between $0.50 and $20.00. */
@Component
public class StandardFeePolicy implements FeePolicy {
  @Override
  public long feeFor(long amountCents) {
    return Math.clamp((amountCents + 50) / 100, 50L, 2_000L);
  }
}
