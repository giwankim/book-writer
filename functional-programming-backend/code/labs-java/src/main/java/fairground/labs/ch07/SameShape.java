package fairground.labs.ch07;

import fairground.core.Result;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public class SameShape {
  static Optional<Integer> halfOptional(int n) {
    return n % 2 == 0 ? Optional.of(n / 2) : Optional.empty();
  }
  static Optional<Integer> minusOneOptional(int n) {
    return n > 0 ? Optional.of(n - 1) : Optional.empty();
  }

  static Stream<Integer> andHalf(int n) { return Stream.of(n, n / 2); }
  static Stream<Integer> andMinusOne(int n) { return Stream.of(n, n - 1); }

  static Result<String, Integer> half(int n) {
    return n % 2 == 0 ? Result.ok(n / 2) : Result.err(n + " is odd");
  }
  static Result<String, Integer> minusOne(int n) {
    return n > 0 ? Result.ok(n - 1) : Result.err(n + " is not positive");
  }

  public static void main(String[] args) {
    System.out.println("--- Java: Optional, Stream, Result");
    System.out.println("Optional  "
        + Optional.of(48)
            .flatMap(SameShape::halfOptional).flatMap(SameShape::minusOneOptional));
    System.out.println("Stream    "
        + Stream.of(48)
            .flatMap(SameShape::andHalf).flatMap(SameShape::andMinusOne).toList());
    System.out.println("Result    "
        + Result.<String, Integer>ok(48)
            .flatMap(SameShape::half).flatMap(SameShape::minusOne));

    System.out.println();
    System.out.println("--- does the grouping matter?");
    for (int n : List.of(50, 48, 7, 0)) {
      var left = half(n).flatMap(SameShape::minusOne).flatMap(SameShape::half);
      var right = half(n).flatMap(a -> minusOne(a).flatMap(SameShape::half));
      System.out.println(n + ": " + left + " / " + right
          + " -> " + (left.equals(right) ? "same" : "DIFFERENT"));
    }
  }
}
