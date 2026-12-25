package nightjar.app

import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class ThreadInfoController {
    @GetMapping("/thread")
    fun thread(): String = Thread.currentThread().let { "virtual=${it.isVirtual} name=${it.name}" }
}

class VirtualThreadProbe {
    @Test
    fun `fifty stay pages with ten Tomcat threads`() = probe("V38-virtual-threads-in-boot", "VirtualThreadProbe") {
        for (enabled in listOf(false, true)) {
            withApp("spring.threads.virtual.enabled=$enabled", "server.tomcat.threads.max=10") { _, port ->
                check(request(port, "GET", "/stays/h-42").statusCode() == 200) // warm-up
                line("spring.threads.virtual.enabled=$enabled")
                line("  handler thread: " + request(port, "GET", "/thread").body())
                val took = millis {
                    val statuses = atOnce(50) { request(port, "GET", "/stays/h-42").statusCode() }
                    check(statuses.all { it.getOrNull() == 200 })
                }
                line("  50 requests at once: $took ms")
                line("  suspending endpoint: " + request(port, "GET", "/stays/h-42/suspending").statusCode())
            }
        }
        withApp { _, port ->
            line("booking the last room")
            repeat(2) {
                request(port, "POST", "/stays/h-42/bookings?guest=ana").let { r -> line("  ${r.statusCode()} ${r.body()}") }
            }
        }
    }
}
