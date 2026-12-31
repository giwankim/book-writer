package fairground.labs.ch04;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.reducing;

import fairground.core.Money;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collector;

public final class SellerTotals {
  enum Status { IN_REVIEW, APPROVED, REJECTED, PAID, FAILED }
  record Entry(String sellerId, Status status, Money amount, Instant requestedAt) {}

  static final Money ZERO = Money.ofCents(0);

  static Map<String, Money> withALoop(List<Entry> entries, YearMonth month) {
    var totals = new TreeMap<String, Money>();
    for (Entry entry : entries) {
      if (entry.status() == Status.REJECTED || entry.status() == Status.FAILED)
        continue;
      var requested = entry.requestedAt().atOffset(ZoneOffset.UTC);
      if (!YearMonth.from(requested).equals(month))
        continue;
      totals.merge(entry.sellerId(), entry.amount(), Money::plus);
    }
    return totals;
  }

  static Map<String, Money> withAStream(List<Entry> entries, YearMonth month) {
    return entries.stream()
        .filter(entry -> entry.status() != Status.REJECTED
            && entry.status() != Status.FAILED)
        .filter(entry -> YearMonth.from(
            entry.requestedAt().atOffset(ZoneOffset.UTC)).equals(month))
        .collect(groupingBy(Entry::sellerId, TreeMap::new,
            reducing(ZERO, Entry::amount, Money::plus)));
  }

  static Map<String, Money> withNames(List<Entry> entries, YearMonth month) {
    return entries.stream()
        .filter(entry -> countsTowardLimit(entry, month))
        .collect(groupingBy(Entry::sellerId, TreeMap::new, totalAmount()));
  }

  static boolean countsTowardLimit(Entry entry, YearMonth month) {
    var requested = YearMonth.from(entry.requestedAt().atOffset(ZoneOffset.UTC));
    return requested.equals(month) && switch (entry.status()) {
      case IN_REVIEW, APPROVED, PAID -> true;
      case REJECTED, FAILED -> false;
    };
  }

  private static Collector<Entry, ?, Money> totalAmount() {
    return reducing(ZERO, Entry::amount, Money::plus);
  }

  private static Entry entry(String seller, Status status, long cents, String at) {
    return new Entry(seller, status, Money.ofCents(cents), Instant.parse(at));
  }

  public static void main(String[] args) {
    var entries = List.of(
        entry("S-1001", Status.PAID, 190_000, "2026-12-03T09:00:00Z"),
        entry("S-1001", Status.PAID, 190_000, "2026-12-08T09:00:00Z"),
        entry("S-1001", Status.PAID, 90_000, "2026-12-12T09:00:00Z"),
        entry("S-1002", Status.PAID, 120_000, "2026-11-30T23:59:59Z"),
        entry("S-1002", Status.FAILED, 48_000, "2026-12-15T09:00:00Z"),
        entry("S-1002", Status.PAID, 48_000, "2026-12-15T10:00:00Z"),
        entry("S-1002", Status.IN_REVIEW, 250_000, "2026-12-15T10:00:00Z"));
    var december = YearMonth.of(2026, 12);

    System.out.println("loop    " + withALoop(entries, december));
    System.out.println("stream  " + withAStream(entries, december));
    System.out.println("named   " + withNames(entries, december));
  }
}
