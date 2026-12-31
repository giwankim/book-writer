package fairground.oop;

public class BelowMinimumException extends RuntimeException {
  public final long minimum;
  public final long requested;

  public BelowMinimumException(long minimum, long requested) {
    super("below minimum: " + requested);
    this.minimum = minimum;
    this.requested = requested;
  }
}
