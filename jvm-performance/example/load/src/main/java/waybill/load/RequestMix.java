package waybill.load;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.time.Duration;
import java.util.SplittableRandom;
import waybill.domain.ScanMessage;
import waybill.domain.ScanType;
import waybill.domain.TrackingIds;
import waybill.sample.ParcelFeed;
import waybill.sample.SampleNetwork;

/**
 * 80 % tracking pages, 19 % scans, 1 % manifests. Request n is the same
 * request in every run.
 */
public final class RequestMix {
    public enum Kind { PAGE, SCAN, MANIFEST, LABEL }

    private static final ScanType[] TYPES = ScanType.values();
    private static final int SCANS_PER_SECOND = 200;
    private static final int LABELS = 20_000;

    private final String base;
    private final int parcels;

    public RequestMix(String base, int parcels) {
        this.base = base;
        this.parcels = parcels;
    }

    public Kind kind(long n) {
        if (n % 100 == 55) return Kind.MANIFEST;
        return n % 5 == 0 ? Kind.SCAN : Kind.PAGE;
    }

    public HttpRequest request(long n) {
        return switch (kind(n)) {
            case PAGE -> get("/parcels/" + inTransit(n));
            case SCAN -> post("/scans", scan(n / 5));
            case MANIFEST -> get("/manifests/" + SampleNetwork.hub(
                    (int) (n / 100 % SampleNetwork.MAIN_HUBS)));
            case LABEL -> label(n);
        };
    }

    /** Labels are printed once each, in order. */
    public HttpRequest label(long n) {
        long id = ParcelFeed.FIRST_ID + n % Math.min(LABELS, parcels);
        return get("/labels/" + TrackingIds.format(id));
    }

    /** One accepted and one delivered parcel in every five scans. */
    private String scan(long n) {
        ScanType type = TYPES[(int) (n % TYPES.length)];
        long round = n / TYPES.length;
        String trackingId = switch (type) {
            case ACCEPTED -> TrackingIds.format(
                    ParcelFeed.FIRST_ID + parcels + round);
            case DELIVERED -> TrackingIds.format(
                    ParcelFeed.FIRST_ID + round % parcels);
            default -> inTransit(~n);
        };
        var random = new SplittableRandom(n);
        return new ScanMessage(trackingId,
                SampleNetwork.hub(random.nextInt(SampleNetwork.HUBS)),
                ParcelFeed.START.plus(Duration.ofDays(5))
                        .plusSeconds(n / SCANS_PER_SECOND),
                type, random.nextInt(200, 20_000)).toLine();
    }

    private String inTransit(long seed) {
        int parcel = new SplittableRandom(seed).nextInt(parcels);
        return TrackingIds.format(ParcelFeed.FIRST_ID + parcel);
    }

    private HttpRequest get(String path) {
        return HttpRequest.newBuilder(URI.create(base + path)).build();
    }

    private HttpRequest post(String path, String body) {
        return HttpRequest.newBuilder(URI.create(base + path))
                .POST(BodyPublishers.ofString(body)).build();
    }
}
