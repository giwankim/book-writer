package waybill.ch05;

public class HumongousEdge {
    private static final int ARRAYS = 20;

    public static void main(String[] args) {
        int length = Integer.parseInt(args[0]);
        var kept = new byte[ARRAYS][];
        for (int i = 0; i < ARRAYS; i++) {
            kept[i] = new byte[length];
        }
        System.out.println(kept.length + " x byte[" + length + "]");
        System.gc();
    }
}
