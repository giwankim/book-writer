package fairground.oop;

public class SellerNotFoundException extends RuntimeException {
  public final String sellerId;

  public SellerNotFoundException(String sellerId) {
    super("no seller " + sellerId);
    this.sellerId = sellerId;
  }
}
