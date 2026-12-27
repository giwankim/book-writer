package waybill.ch01;

import java.util.SplittableRandom;

public class CacheWalk {
    private static final int LENGTH = 32 * 1024 * 1024;
    private static final int ROUNDS = 5;

    public static void main(String[] args) {
        var values = new long[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            values[i] = i;
        }
        int[] inOrder = inOrder();
        int[] shuffled = shuffled();
        System.out.println("round   in order   shuffled   (ns per element)");
        for (int round = 1; round <= ROUNDS; round++) {
            System.out.printf("%5d %10.2f %10.2f%n", round,
                    walk(values, inOrder), walk(values, shuffled));
        }
    }

    private static double walk(long[] values, int[] order) {
        long start = System.nanoTime();
        long sum = sum(values, order);
        long elapsed = System.nanoTime() - start;
        if (sum != (LENGTH - 1L) * LENGTH / 2) {
            throw new AssertionError("wrong sum: " + sum);
        }
        return (double) elapsed / LENGTH;
    }

    private static long sum(long[] values, int[] order) {
        long sum = 0;
        for (int index : order) {
            sum += values[index];
        }
        return sum;
    }

    private static int[] inOrder() {
        var order = new int[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            order[i] = i;
        }
        return order;
    }

    private static int[] shuffled() {
        int[] order = inOrder();
        var random = new SplittableRandom(42);
        for (int i = LENGTH - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int swapped = order[i];
            order[i] = order[j];
            order[j] = swapped;
        }
        return order;
    }
}
