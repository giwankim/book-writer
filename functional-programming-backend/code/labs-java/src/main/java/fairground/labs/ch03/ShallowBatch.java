package fairground.labs.ch03;

import fairground.core.Money;
import java.util.ArrayList;
import java.util.List;

public final class ShallowBatch {
  /** Every field is final. The list behind the field is not. */
  record LeakyBatch(String sellerId, List<Money> amounts) {}

  record Batch(String sellerId, List<Money> amounts) {
    Batch { amounts = List.copyOf(amounts); }

    Batch withAmount(Money amount) {
      var longer = new ArrayList<>(amounts);
      longer.add(amount);
      return new Batch(sellerId, longer);
    }
  }

  static void show(String step, LeakyBatch leaky, Batch batch) {
    System.out.printf("%-24s leaky %-23s batch %s%n",
        step, leaky.amounts(), batch.amounts());
  }

  public static void main(String[] args) {
    var fifty = Money.ofCents(5_000);
    var source = new ArrayList<>(List.of(Money.ofCents(48_000)));

    var leaky = new LeakyBatch("S-1002", source);
    var batch = new Batch("S-1002", source);
    show("at first", leaky, batch);

    source.add(fifty);
    show("source.add(…)", leaky, batch);

    leaky.amounts().add(fifty);
    show("leaky.amounts().add(…)", leaky, batch);
    try {
      batch.amounts().add(fifty);
    } catch (UnsupportedOperationException e) {
      System.out.println("batch.amounts().add(…)   " + e.getClass().getSimpleName());
    }

    var longer = batch.withAmount(fifty);
    System.out.println("batch.withAmount(…)      new batch " + longer.amounts()
        + ", old batch " + batch.amounts());
  }
}
