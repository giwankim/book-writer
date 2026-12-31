package fairground.labs.ch08;

import fairground.core.Memo;
import fairground.core.Money;
import java.util.List;

public class ParseTable {
  record Row(String label, String raw) {}

  public static void main(String[] args) {
    System.out.println("Money.parse");
    var amounts = List.of(
        "480.00", "480", "480.5", "0480.00", "0", "480.005", "4.8.0", "-1.00",
        "1e3", "1,000.00", "$480", " 480.00", "");
    for (var raw : amounts) {
      var answer = Money.parse(raw)
          .fold(error -> error.code(), money -> money.cents() + " cents");
      System.out.printf("  %-12s %s%n", '"' + raw + '"', answer);
    }

    System.out.println("Memo.parse");
    for (var row : List.of(
        new Row("18 characters", "December kiln fund"),
        new Row("35 characters", "x".repeat(35)),
        new Row("36 characters", "x".repeat(36)),
        new Row("one space", " "),
        new Row("empty", ""))) {
      var answer = Memo.parse(row.raw()).fold(error -> error.code(), memo -> "ok");
      System.out.printf("  %-14s %s%n", row.label(), answer);
    }
  }
}
