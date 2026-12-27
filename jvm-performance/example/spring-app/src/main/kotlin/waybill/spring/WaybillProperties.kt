package waybill.spring

import java.nio.file.Path
import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties

/** The same -Dwaybill.* properties as the plain edition, and two more. */
@ConfigurationProperties("waybill")
data class WaybillProperties(
    val release: String,
    val parcels: Int,
    val runFor: Duration,
    val courierJar: Path,
    val courier: Courier,
) {
    data class Courier(val apiKey: String, val reloadEvery: Duration) {
        override fun toString() = "Courier(reloadEvery=$reloadEvery)"
    }

    private val current = VERSIONS.indexOf(release)

    init {
        require(current >= 0) { "unknown release $release" }
    }

    fun since(version: String) = current >= VERSIONS.indexOf(version)

    companion object {
        val VERSIONS = listOf(
            "1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7",
        )
    }
}
