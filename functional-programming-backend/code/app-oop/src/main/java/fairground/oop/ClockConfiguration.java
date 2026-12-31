package fairground.oop;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
class ClockConfiguration {
  /** FAIRGROUND_NOW pins the clock, so that the book's runs always see the same day. */
  @Bean
  Clock clock(Environment environment) {
    String now = environment.getProperty("FAIRGROUND_NOW");
    return now == null
        ? Clock.systemUTC()
        : Clock.fixed(Instant.parse(now), ZoneOffset.UTC);
  }
}
