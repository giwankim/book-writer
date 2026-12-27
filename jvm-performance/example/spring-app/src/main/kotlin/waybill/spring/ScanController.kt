package waybill.spring

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import waybill.domain.ScanMessage

@RestController
class ScanController(private val parcels: ParcelService) {
    @PostMapping("/scans")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun accept(@RequestBody lines: String) {
        lines.lineSequence()
            .filter { it.isNotEmpty() }
            .map(ScanMessage::parse)
            .forEach(parcels::accept)
    }
}
