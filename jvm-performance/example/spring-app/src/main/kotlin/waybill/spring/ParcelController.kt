package waybill.spring

import jakarta.servlet.http.HttpServletResponse
import java.nio.channels.Channels
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import waybill.domain.TrackingIds
import waybill.label.LabelCache

@RestController
class ParcelController(
    private val parcels: ParcelService,
    private val courierLinks: CourierLinks,
    private val labels: LabelCache?,
) {
    @GetMapping("/parcels/{trackingId}")
    fun page(@PathVariable trackingId: String): ResponseEntity<String> {
        TrackingIds.parse(trackingId)
        val page = parcels.trackingPage(trackingId)
            ?: return ResponseEntity.notFound().build()
        val link = courierLinks.urlFor(trackingId)
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .header(HttpHeaders.LINK, "<$link>; rel=\"courier\"")
            .body(page)
    }

    @GetMapping("/labels/{trackingId}")
    fun label(
        @PathVariable trackingId: String,
        response: HttpServletResponse,
    ) {
        if (labels == null) {
            response.status = 404
            return
        }
        val label = labels.label(trackingId)
        response.contentType = "image/x-label"
        response.setContentLength(label.remaining())
        Channels.newChannel(response.outputStream).write(label)
    }
}
