package fairground.oop;

public class SellerSuspendedException extends RuntimeException {
  public final String sellerId;

  public SellerSuspendedException(String sellerId) {
    super("seller suspended: " + sellerId);
    this.sellerId = sellerId;
  }
}
