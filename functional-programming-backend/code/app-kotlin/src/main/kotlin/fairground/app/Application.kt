package fairground.app

import java.net.http.HttpClient
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset.UTC
import java.util.concurrent.TimeUnit
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled

@SpringBootApplication
class Application

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}

@Configuration
class Outside {
    /** Real time, unless a run of the examples pins it. */
    @Bean fun clock(@Value("\${fairground.now}") now: String): Clock =
        if (now.isEmpty()) Clock.systemUTC() else Clock.fixed(Instant.parse(now), UTC)

    @Bean fun httpClient(): HttpClient = HttpClient.newHttpClient()
}

@Configuration
@EnableScheduling
class Schedules(private val resendStuck: ResendStuck) {
    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    suspend fun resend() {
        resendStuck()
    }
}
