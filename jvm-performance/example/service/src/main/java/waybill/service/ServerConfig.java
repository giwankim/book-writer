package waybill.service;

import java.nio.file.Path;
import java.time.Duration;
import waybill.sample.ParcelFeed;

/** Everything the server reads from -Dwaybill.* properties. */
public record ServerConfig(String release, int port, Duration runFor,
                           int parcels, Path courierJar, Path archiveDir,
                           Duration archiveEvery) {

    public static ServerConfig fromProperties() {
        String jar = System.getProperty("waybill.courierJar");
        return new ServerConfig(
                System.getProperty("waybill.release", "1.0"),
                Integer.getInteger("waybill.port", 8080),
                duration("waybill.runFor", "40s"),
                Integer.getInteger("waybill.parcels", ParcelFeed.PARCELS),
                jar == null ? null : Path.of(jar),
                Path.of(System.getProperty(
                        "waybill.archiveDir", "out/archive")),
                duration("waybill.archiveEvery", "5s"));
    }

    private static Duration duration(String property, String fallback) {
        return Duration.parse(
                "PT" + System.getProperty(property, fallback));
    }
}
