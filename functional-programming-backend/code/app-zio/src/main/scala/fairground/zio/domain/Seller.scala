package fairground.zio.domain

enum SellerStatus {
  case ACTIVE, SUSPENDED
}

enum Tier(val monthlyLimit: Money) {
  case STARTER extends Tier(Money.ofCents(500_000))
  case ESTABLISHED extends Tier(Money.ofCents(5_000_000))
}

final case class Seller(
    id: SellerId,
    name: String,
    status: SellerStatus,
    tier: Tier,
    available: Money
) {
  def reserve(amount: Money): Seller = copy(available = available - amount)
  def release(amount: Money): Seller = copy(available = available + amount)
}
