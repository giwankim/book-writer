package fairground.labs.ch04;

import java.util.Collections;
import java.util.List;
import java.util.function.ToLongFunction;

public final class DeepSum {
  static long sum(List<Long> cents, int from) {
    if (from == cents.size()) return 0;
    return cents.get(from) + sum(cents, from + 1);
  }

  /** The recursive call comes last. The JVM keeps the frame anyway. */
  static long sumInTailPosition(List<Long> cents, int from, long soFar) {
    if (from == cents.size()) return soFar;
    return sumInTailPosition(cents, from + 1, soFar + cents.get(from));
  }

  static void show(String name, int size, ToLongFunction<List<Long>> sum) {
    String result;
    try {
      result = "" + sum.applyAsLong(Collections.nCopies(size, 100L));
    } catch (StackOverflowError e) {
      result = "StackOverflowError";
    }
    System.out.printf("%-18s %,9d amounts  %s%n", name, size, result);
  }

  public static void main(String[] args) {
    for (int size : new int[] {1_000, 1_000_000}) {
      show("sum", size, cents -> sum(cents, 0));
      show("sumInTailPosition", size, cents -> sumInTailPosition(cents, 0, 0));
      show("reduce", size, cents -> cents.stream().reduce(0L, Long::sum));
    }
  }
}
