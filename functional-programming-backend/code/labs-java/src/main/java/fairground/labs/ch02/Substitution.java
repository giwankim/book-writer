package fairground.labs.ch02;

import static fairground.core.Payouts.feeFor;

import fairground.core.Money;

public final class Substitution {
  static Money loggedFeeFor(Money amount) {
    Money fee = feeFor(amount);
    System.out.println("  log: the fee for " + amount + " is " + fee);
    return fee;
  }

  public static void main(String[] args) {
    Money x = Money.ofCents(48_000);

    System.out.println("feeFor(x) + feeFor(x)");
    System.out.println("  = " + feeFor(x).plus(feeFor(x)));
    System.out.println("fee + fee, where fee = feeFor(x)");
    Money fee = feeFor(x);
    System.out.println("  = " + fee.plus(fee));

    System.out.println("loggedFeeFor(x) + loggedFeeFor(x)");
    System.out.println("  = " + loggedFeeFor(x).plus(loggedFeeFor(x)));
    System.out.println("fee + fee, where fee = loggedFeeFor(x)");
    Money logged = loggedFeeFor(x);
    System.out.println("  = " + logged.plus(logged));
  }
}
