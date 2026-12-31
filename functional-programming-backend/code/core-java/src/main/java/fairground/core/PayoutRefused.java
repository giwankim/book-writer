package fairground.core;

import java.util.List;

public sealed interface PayoutRefused {
  record InvalidRequest(List<FieldError> errors) implements PayoutRefused {
    public InvalidRequest { errors = List.copyOf(errors); }
  }
  record SellerNotFound(SellerId sellerId) implements PayoutRefused {}
  record PayoutIdReused(PayoutId payoutId) implements PayoutRefused {}
  record SellerSuspended(SellerId sellerId) implements PayoutRefused {}
  record BelowMinimum(Money minimum, Money requested) implements PayoutRefused {}
  record InsufficientBalance(Money available, Money requested) implements PayoutRefused {}
  record MonthlyLimitExceeded(Money limit, Money used, Money requested) implements PayoutRefused {}
}
