package fairground.domain

enum class SellerStatus { ACTIVE, SUSPENDED }

enum class Tier(val monthlyLimit: Money) {
    STARTER(Money.ofCents(500_000)),
    ESTABLISHED(Money.ofCents(5_000_000)),
}

data class Seller(
    val id: SellerId,
    val name: String,
    val status: SellerStatus,
    val tier: Tier,
    val available: Money,
) {
    fun reserve(amount: Money): Seller = copy(available = available - amount)
    fun release(amount: Money): Seller = copy(available = available + amount)
}
