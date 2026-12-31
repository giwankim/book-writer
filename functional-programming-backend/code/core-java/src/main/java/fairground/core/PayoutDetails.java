package fairground.core;

import java.time.Instant;

public record PayoutDetails(
    PayoutId id, SellerId sellerId, Money amount, Money fee, Memo memo, Instant requestedAt) {
  public Money net() { return amount.minus(fee); }
}
