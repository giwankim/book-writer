package fairground.zio.domain

enum PayoutRefused {
  case InvalidRequest(errors: List[FieldError])
  case SellerNotFound(sellerId: SellerId)
  case PayoutIdReused(payoutId: PayoutId)
  case SellerSuspended(sellerId: SellerId)
  case BelowMinimum(minimum: Money, requested: Money)
  case InsufficientBalance(available: Money, requested: Money)
  case MonthlyLimitExceeded(limit: Money, used: Money, requested: Money)
}
