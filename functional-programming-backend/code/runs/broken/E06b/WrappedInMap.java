import fairground.core.Money;
import java.math.BigDecimal;
import java.util.List;

class WrappedInMap {
  static class NotADecimal extends Exception {}

  static Money parse(String raw) throws NotADecimal {
    if (!raw.matches("\\d{1,13}(\\.\\d{1,2})?")) throw new NotADecimal();
    return Money.ofCents(new BigDecimal(raw).movePointRight(2).longValueExact());
  }

  static List<Money> all(List<String> raws) {
    return raws.stream().map(raw -> {
      try {
        return parse(raw);
      } catch (NotADecimal e) {
        throw new RuntimeException(e);
      }
    }).toList();
  }
}
