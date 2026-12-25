package nightjar.app

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.resilience.annotation.EnableResilientMethods

@SpringBootApplication
@EnableResilientMethods // turns on @ConcurrencyLimit
class NightjarApplication

fun main(args: Array<String>) {
    runApplication<NightjarApplication>(*args)
}
