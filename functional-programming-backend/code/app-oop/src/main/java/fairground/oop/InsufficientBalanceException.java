package fairground.oop;

public class InsufficientBalanceException extends RuntimeException {
  public final long available;
  public final long requested;

  public InsufficientBalanceException(long available, long requested) {
    super("available " + available + ", requested " + requested);
    this.available = available;
    this.requested = requested;
  }
}
