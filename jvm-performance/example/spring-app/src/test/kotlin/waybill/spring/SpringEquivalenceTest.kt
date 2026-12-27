package waybill.spring

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.nio.file.Path
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.boot.runApplication
import waybill.load.RequestMix
import waybill.service.Releases
import waybill.service.ServerConfig
import waybill.service.WaybillServer

/** Both editions answer the same requests with the same bytes. */
class SpringEquivalenceTest {
    @TempDir
    lateinit var archive: Path

    @ParameterizedTest
    @MethodSource("versions")
    fun `answers match the plain edition`(version: String) {
        val labels = if (version < "1.6") 0L else 20L
        val expected = plainAnswers(version, labels)
        val actual = springAnswers(version, labels)
        assertTrue(expected[1].contains("\"scans\":[{\"hub\":"))
        assertEquals(expected.size, actual.size)
        for (n in expected.indices) {
            assertEquals(expected[n], actual[n], "request $n")
        }
    }

    private fun plainAnswers(version: String, labels: Long): List<String> {
        val jar = Path.of(System.getProperty("waybill.courierJar"))
        val config = ServerConfig(
            version, 0, Duration.ZERO, PARCELS, jar, archive, Duration.ZERO,
        )
        return WaybillServer.start(config).use { answers(it.port(), labels) }
    }

    private fun springAnswers(version: String, labels: Long): List<String> =
        runApplication<WaybillApplication>(
            "--waybill.release=$version",
            "--waybill.parcels=$PARCELS",
            "--server.port=0",
            "--management.server.port=0",
        ).use {
            val port = it.environment.getProperty("local.server.port")
            answers(port!!.toInt(), labels)
        }

    private fun answers(port: Int, labels: Long): List<String> {
        val base = "http://localhost:$port"
        val mix = RequestMix(base, PARCELS)
        val requests = (0L until REQUESTS).map(mix::request) +
            (0L until labels).map(mix::label) +
            listOf("/parcels/nonsense", "/parcels/WB000000000001",
                "/manifests/XXX-01").map {
                HttpRequest.newBuilder(URI.create(base + it)).build()
            }
        HttpClient.newHttpClient().use { client ->
            return requests.map { request ->
                val answer = client.send(request, BodyHandlers.ofString())
                val headers = answer.headers()
                val link = headers.firstValue("Link").orElse("")
                "${answer.statusCode()} $link ${answer.body()}"
            }
        }
    }

    companion object {
        private const val PARCELS = 5_000
        private const val REQUESTS = 5_000L

        @JvmStatic
        fun versions(): List<String> = Releases.VERSIONS
    }
}
