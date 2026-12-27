package waybill.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import waybill.load.RequestMix;

/** Every release answers the same requests with the same bytes. */
class ReleaseEquivalenceTest {
    private static final int PARCELS = 5_000;
    private static final int REQUESTS = 5_000;

    @TempDir
    static Path archive;
    static List<String> expected;

    static Stream<String> laterReleases() {
        return Releases.VERSIONS.stream().skip(1);
    }

    @BeforeAll
    static void askFirstRelease() throws Exception {
        expected = answers("1.0");
        assertTrue(expected.get(1).contains("\"scans\":[{\"hub\":"));
        assertTrue(expected.get(55).contains("tracking_id,scanned_at"));
    }

    @ParameterizedTest
    @MethodSource("laterReleases")
    void answersAreIdentical(String version) throws Exception {
        List<String> actual = answers(version);
        for (int n = 0; n < REQUESTS; n++) {
            assertEquals(expected.get(n), actual.get(n), "request " + n);
        }
    }

    private static List<String> answers(String version)
            throws IOException, InterruptedException {
        var config = new ServerConfig(version, 0, Duration.ZERO, PARCELS,
                Path.of(System.getProperty("waybill.courierJar")),
                archive, Duration.ZERO);
        var answers = new ArrayList<String>();
        try (var server = WaybillServer.start(config);
             var client = HttpClient.newHttpClient()) {
            var mix = new RequestMix(
                    "http://localhost:" + server.port(), PARCELS);
            for (int n = 0; n < REQUESTS; n++) {
                var response = client.send(
                        mix.request(n), BodyHandlers.ofString());
                assertTrue(response.statusCode() < 300);
                String link = response.headers()
                        .firstValue("Link").orElse("");
                answers.add(response.statusCode() + link + response.body());
            }
        }
        return answers;
    }
}
