package nightjar.app

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConcurrencyLimitProbe {
    @Test
    fun `two hundred callers, ten at a time`() = probe("V42-concurrency-limit", "ConcurrencyLimitProbe") {
        withApp { context, _ ->
            val gateway = context.getBean(SupplierGateway::class.java)
            val took = millis { atOnce(200) { gateway.cobaltQuote("h-42") } }
            line("200 calls: $took ms, ${gateway.cobaltStats()}")
            assertEquals(10, gateway.cobaltStats().maxConcurrent())
        }
    }
}
