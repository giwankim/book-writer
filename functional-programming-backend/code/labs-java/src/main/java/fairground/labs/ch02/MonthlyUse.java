package fairground.labs.ch02;

import fairground.core.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;

public final class MonthlyUse {
  record Entry(Money amount, Instant requestedAt) {}

  /** Stands in for the computer's clock, so that the lab can move it. */
  static Clock clock = Clock.systemUTC();

  static Money usedThisMonthLegacy(List<Entry> entries) {
    return usedIn(YearMonth.now(clock), entries);
  }

  static Money usedThisMonth(List<Entry> entries, Instant now) {
    return usedIn(monthOf(now), entries);
  }

  private static Money usedIn(YearMonth month, List<Entry> entries) {
    return entries.stream()
        .filter(entry -> monthOf(entry.requestedAt()).equals(month))
        .map(Entry::amount)
        .reduce(Money.ofCents(0), Money::plus);
  }

  private static YearMonth monthOf(Instant instant) {
    return YearMonth.from(instant.atOffset(ZoneOffset.UTC));
  }

  public static void main(String[] args) {
    var ines = List.of(
        new Entry(Money.ofCents(190_000), Instant.parse("2026-12-03T09:00:00Z")),
        new Entry(Money.ofCents(190_000), Instant.parse("2026-12-08T09:00:00Z")),
        new Entry(Money.ofCents(90_000), Instant.parse("2026-12-12T09:00:00Z")));
    var december = Instant.parse("2026-12-31T23:59:59Z");
    var january = Instant.parse("2027-01-01T00:00:00Z");

    String row = "%-22s %-10s %-14s %s%n";
    System.out.printf(row, "", "legacy(e)", "pure(e, dec)", "pure(e, jan)");
    for (Instant wall : List.of(december, january)) {
      clock = Clock.fixed(wall, ZoneOffset.UTC);
      System.out.printf(row, wall, usedThisMonthLegacy(ines),
          usedThisMonth(ines, december), usedThisMonth(ines, january));
    }
  }
}
