package fairground.oop;

public class MonthlyLimitExceededException extends RuntimeException {
  public final long limit;
  public final long used;
  public final long requested;

  public MonthlyLimitExceededException(long limit, long used, long requested) {
    super("limit " + limit + ", used " + used + ", requested " + requested);
    this.limit = limit;
    this.used = used;
    this.requested = requested;
  }
}
