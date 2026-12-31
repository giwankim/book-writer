package fairground.labs.ch06;

import static fairground.labs.ch06.SampleTable.INES;
import static fairground.labs.ch06.SampleTable.NOW;
import static fairground.labs.ch06.SampleTable.TOMAS;
import static fairground.labs.ch06.SampleTable.request;

import fairground.core.Money;
import fairground.core.Seller;
import fairground.core.SellerId;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

public final class WrapComparison {
  static final Store UP = new Store() {
    public Optional<Seller> findSeller(SellerId id) {
      return Stream.of(INES, TOMAS).filter(s -> s.id().equals(id)).findFirst();
    }
    public Money usedThisMonth(SellerId id, Instant now) {
      return Money.ofCents(id.equals(INES.id()) ? 470_000 : 0);
    }
  };

  static final Store DOWN = new Store() {
    public Optional<Seller> findSeller(SellerId id) { throw new DatabaseDown(); }
    public Money usedThisMonth(SellerId id, Instant now) { throw new DatabaseDown(); }
  };

  /** What a framework does once, for every request. */
  static String lastResort(Supplier<String> handler) {
    try {
      return handler.get();
    } catch (RuntimeException e) {
      return "error " + e.getClass().getSimpleName();
    }
  }

  static void show(String what, Store store, String seller) {
    var request = request(new SellerId(seller), 48_000);
    System.out.printf("%-15s %-30s %s%n", what,
        lastResort(() -> new WrapEverything(store).answer(request, NOW)),
        lastResort(() -> new WrapRefusals(store).answer(request, NOW)));
  }

  public static void main(String[] args) {
    System.out.printf("%-15s %-30s %s%n", "", "WrapEverything", "WrapRefusals");
    show("S-1002", UP, "S-1002");
    show("S-1001", UP, "S-1001");
    show("no such seller", UP, "S-9999");
    show("database down", DOWN, "S-1002");
  }
}
