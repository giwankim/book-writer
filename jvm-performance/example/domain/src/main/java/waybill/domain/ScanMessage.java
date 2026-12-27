package waybill.domain;

import java.time.Instant;

/**
 * One line from a hub scanner. The weight is known only when a parcel
 * is accepted:
 * {@code WB000000123456,BER-02,2026-12-26T08:15:30Z,ACCEPTED,1250}
 */
public record ScanMessage(String trackingId, String hub, Instant at,
                          ScanType type, int weightGrams) {

    public static ScanMessage parse(String line) {
        String[] fields = line.split(",");
        if (fields.length < 4) {
            throw new IllegalArgumentException("not a scan: " + line);
        }
        int weight = fields.length > 4 ? Integer.parseInt(fields[4]) : 0;
        return new ScanMessage(fields[0], fields[1],
                Instant.parse(fields[2]), ScanType.valueOf(fields[3]),
                weight);
    }

    public String toLine() {
        String line = trackingId + "," + hub + "," + at + "," + type;
        return type == ScanType.ACCEPTED ? line + "," + weightGrams : line;
    }
}
