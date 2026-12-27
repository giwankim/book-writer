package waybill.spring

import java.lang.management.ManagementFactory
import org.springframework.beans.factory.getBean
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.cache.annotation.EnableCaching
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableCaching
@EnableScheduling
class WaybillApplication

/** Prints the same line as the plain edition, and ends like it. */
fun main(args: Array<String>) {
    runApplication<WaybillApplication>(*args).use { context ->
        val waybill = context.getBean<WaybillProperties>()
        val port = context.environment.getProperty("local.server.port")
        val uptime = ManagementFactory.getRuntimeMXBean().uptime
        println(
            "Waybill %s ready on port %s after %,d ms"
                .format(waybill.release, port, uptime),
        )
        Thread.sleep(waybill.runFor)
    }
}
