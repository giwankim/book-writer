package fairground.oop;

import java.math.BigDecimal;

/** Cents inside the service, "480.00" on the wire. */
public final class Dollars {
  private Dollars() {}

  public static long toCents(String amount) {
    return new BigDecimal(amount).movePointRight(2).longValueExact();
  }

  public static String format(long cents) {
    return BigDecimal.valueOf(cents, 2).toPlainString();
  }
}
