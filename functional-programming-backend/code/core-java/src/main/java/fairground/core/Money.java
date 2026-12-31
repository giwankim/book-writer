package fairground.core;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** US dollars, counted in cents. Never negative. */
public record Money(long cents) implements Comparable<Money> {
  private static final Pattern DECIMAL = Pattern.compile("\\d{1,13}(\\.\\d{1,2})?");

  public Money {
    if (cents < 0) throw new IllegalArgumentException("negative money: " + cents);
  }

  public static Money ofCents(long cents) { return new Money(cents); }

  public static Result<FieldError, Money> parse(String raw) {
    if (raw == null || !DECIMAL.matcher(raw).matches())
      return Result.err(new FieldError("amount", "not-a-decimal"));
    return Result.ok(new Money(new BigDecimal(raw).movePointRight(2).longValueExact()));
  }

  public Money plus(Money other) { return new Money(Math.addExact(cents, other.cents)); }
  public Money minus(Money other) { return new Money(cents - other.cents); }

  @Override public int compareTo(Money other) { return Long.compare(cents, other.cents); }
  @Override public String toString() { return BigDecimal.valueOf(cents, 2).toPlainString(); }
}
