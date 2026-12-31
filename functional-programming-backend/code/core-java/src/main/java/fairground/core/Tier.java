package fairground.core;

public enum Tier {
  STARTER(Money.ofCents(500_000)),
  ESTABLISHED(Money.ofCents(5_000_000));

  private final Money monthlyLimit;

  Tier(Money monthlyLimit) { this.monthlyLimit = monthlyLimit; }

  public Money monthlyLimit() { return monthlyLimit; }
}
