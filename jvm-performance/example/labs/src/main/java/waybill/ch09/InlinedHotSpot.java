package waybill.ch09;

import java.util.SplittableRandom;

public class InlinedHotSpot {
    static int checkDigit(long id) {
        int sum = 0;
        for (int place = 0; place < 12; place++) {
            int digit = (int) (id % 10);
            sum += place % 2 == 0 ? 3 * digit : digit;
            id /= 10;
        }
        return (10 - sum % 10) % 10;
    }

    static int postage(int grams) {
        return grams < 1_000 ? 349 : 349 + (grams - 1_000) / 10;
    }

    static long invoice(long[] ids, int[] grams) {
        long total = 0;
        for (int i = 0; i < ids.length; i++) {
            total += postage(grams[i]);
            total += checkDigit(ids[i]);
        }
        return total;
    }

    public static void main(String[] args) {
        var random = new SplittableRandom(9);
        long[] ids = random.longs(200_000, 0, 1_000_000_000_000L).toArray();
        int[] grams = random.ints(200_000, 100, 30_000).toArray();
        long end = System.nanoTime() + 15_000_000_000L;
        long total = 0;
        long invoices = 0;
        while (System.nanoTime() < end) {
            total += invoice(ids, grams);
            invoices++;
        }
        System.out.printf("%,d invoices, total %,d%n", invoices, total);
    }
}
