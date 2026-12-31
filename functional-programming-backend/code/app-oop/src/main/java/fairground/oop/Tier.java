package fairground.oop;

public enum Tier {
  STARTER(500_000),
  ESTABLISHED(5_000_000);

  private final long monthlyLimitCents;

  Tier(long monthlyLimitCents) { this.monthlyLimitCents = monthlyLimitCents; }

  public long monthlyLimitCents() { return monthlyLimitCents; }
}
