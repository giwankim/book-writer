package waybill.ch10;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.HashMap;
import org.openjdk.jol.info.GraphLayout;
import waybill.kt.Numbers;

public final class PrimitiveCollections {
    private static final int N = 1_000_000;

    public static void main(String[] args) {
        System.out.printf("%-26s %12s %10s %10s%n",
                "1,000,000 elements", "bytes", "B/element", "objects");
        row("IntArray", Numbers.intArray(N));
        row("fastutil IntArrayList",
                IntArrayList.wrap(Numbers.intArray(N)));
        row("Array<Int>", Numbers.array(N));
        row("List<Int>", Numbers.list(N));
        row("List<Int>, all below 100", Numbers.smallNumbers(N));

        var boxed = new HashMap<Long, Integer>();
        var primitive = new Long2IntOpenHashMap();
        for (int i = 0; i < N; i++) {
            boxed.put(1_000L + i, 1_000 + i);
            primitive.put(1_000L + i, 1_000 + i);
        }
        row("HashMap<Long, Integer>", boxed);
        row("Long2IntOpenHashMap", primitive);
    }

    private static void row(String name, Object data) {
        var graph = GraphLayout.parseInstance(data);
        System.out.printf("%-26s %,12d %10.1f %,10d%n", name,
                graph.totalSize(), (double) graph.totalSize() / N,
                graph.totalCount());
    }
}
