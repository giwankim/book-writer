package fairground.either;

import java.util.UUID;

public sealed interface PayoutRefused {
  record SellerNotFound(String sellerId) implements PayoutRefused {}
  record PayoutIdReused(UUID payoutId) implements PayoutRefused {}
  record SellerSuspended(String sellerId) implements PayoutRefused {}
  record BelowMinimum(long minimum, long requested) implements PayoutRefused {}
  record InsufficientBalance(long available, long requested) implements PayoutRefused {}
  record MonthlyLimitExceeded(long limit, long used, long requested)
      implements PayoutRefused {}
}
