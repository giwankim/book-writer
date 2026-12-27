package waybill.spring

import jakarta.servlet.http.HttpServletResponse
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import waybill.manifest.HubLedger
import waybill.manifest.ManifestExporter

@RestController
class ManifestController(
    private val ledger: HubLedger,
    private val exporter: ManifestExporter,
) {
    @GetMapping("/manifests/{hub}")
    fun export(@PathVariable hub: String, response: HttpServletResponse) {
        if (ledger.rowCount(hub) == 0) {
            response.status = 404
            return
        }
        response.contentType = "text/csv"
        exporter.export(hub, response.outputStream)
    }
}
