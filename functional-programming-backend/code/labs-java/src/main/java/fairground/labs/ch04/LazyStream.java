package fairground.labs.ch04;

import fairground.core.Money;
import fairground.core.Payouts;
import java.util.List;

public final class LazyStream {
  static boolean large(Money amount) {
    System.out.println("  large? " + amount);
    return amount.compareTo(Money.ofCents(40_000)) >= 0;
  }

  static Money fee(Money amount) {
    System.out.println("  fee of " + amount);
    return Payouts.feeFor(amount);
  }

  public static void main(String[] args) {
    var amounts = List.of(
        Money.ofCents(10_000), Money.ofCents(48_000), Money.ofCents(250_000));

    System.out.println("no terminal operation");
    var fees = amounts.stream().filter(LazyStream::large).map(LazyStream::fee);
    System.out.println("  (nothing yet)");

    System.out.println("toList()");
    System.out.println("  " + fees.toList());

    System.out.println("toList() again");
    try {
      fees.toList();
    } catch (IllegalStateException e) {
      System.out.println("  " + e.getMessage());
    }

    System.out.println("findFirst() on a new stream");
    var first = amounts.stream()
        .filter(LazyStream::large).map(LazyStream::fee).findFirst();
    System.out.println("  " + first.orElseThrow());
  }
}
