package waybill.domain;

import java.nio.charset.StandardCharsets;

/** Tracking numbers look like WB000000123456: "WB" and twelve digits. */
public final class TrackingIds {
    private static final int LENGTH = 14;

    private TrackingIds() {}

    public static long parse(String id) {
        if (id.length() != LENGTH || !id.startsWith("WB")) {
            throw new IllegalArgumentException("not a tracking id: " + id);
        }
        return Long.parseLong(id, 2, LENGTH, 10);
    }

    public static String format(long id) {
        var chars = new byte[LENGTH];
        chars[0] = 'W';
        chars[1] = 'B';
        for (int i = LENGTH - 1; i > 1; i--) {
            chars[i] = (byte) ('0' + id % 10);
            id /= 10;
        }
        return new String(chars, StandardCharsets.ISO_8859_1);
    }
}
