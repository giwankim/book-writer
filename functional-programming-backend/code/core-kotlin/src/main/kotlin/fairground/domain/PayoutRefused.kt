package fairground.domain

import arrow.core.NonEmptyList

sealed interface PayoutRefused {
    data class InvalidRequest(val errors: NonEmptyList<FieldError>) : PayoutRefused
    data class SellerNotFound(val sellerId: SellerId) : PayoutRefused
    data class PayoutIdReused(val payoutId: PayoutId) : PayoutRefused
    data class SellerSuspended(val sellerId: SellerId) : PayoutRefused
    data class BelowMinimum(val minimum: Money, val requested: Money) : PayoutRefused
    data class InsufficientBalance(val available: Money, val requested: Money) : PayoutRefused
    data class MonthlyLimitExceeded(val limit: Money, val used: Money, val requested: Money) : PayoutRefused
}
