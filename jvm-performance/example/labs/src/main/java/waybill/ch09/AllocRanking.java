package waybill.ch09;

public class AllocRanking {
    record Tick(long at, int hub) {}

    private static final Object[] recent = new Object[1024];
    private static int next;

    static void keep(Object object) {
        recent[next++ & 1023] = object;
    }

    static void ticks() {
        for (int i = 0; i < 1_000; i++) {
            keep(new Tick(i, i % 120));
        }
    }

    static void histories() {
        for (int i = 0; i < 20; i++) {
            keep(new int[1_000]);
        }
    }

    static void block() {
        keep(new byte[200_000]);
    }

    public static void main(String[] args) {
        long end = System.nanoTime() + 20_000_000_000L;
        long rounds = 0;
        while (System.nanoTime() < end) {
            ticks();
            histories();
            block();
            rounds++;
        }
        long objects = rounds * 1_021;
        long bytes = rounds * (1_000 * 24 + 20 * 4_016 + 200_016);
        System.out.println("allocated          objects             bytes");
        row("Tick", rounds * 1_000, objects, rounds * 24_000, bytes);
        row("int[]", rounds * 20, objects, rounds * 80_320, bytes);
        row("byte[]", rounds, objects, rounds * 200_016, bytes);
    }

    private static void row(String name, long count, long objects,
                            long size, long bytes) {
        System.out.printf("%-7s %,13d %5.1f%% %,9d MB %5.1f%%%n", name,
                count, 100.0 * count / objects,
                size >> 20, 100.0 * size / bytes);
    }
}
