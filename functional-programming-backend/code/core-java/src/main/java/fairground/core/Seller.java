package fairground.core;

public record Seller(SellerId id, String name, SellerStatus status, Tier tier, Money available) {
  public Seller withAvailable(Money available) { return new Seller(id, name, status, tier, available); }
  public Seller reserve(Money amount) { return withAvailable(available.minus(amount)); }
  public Seller release(Money amount) { return withAvailable(available.plus(amount)); }
}
