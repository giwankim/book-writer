package fairground.oop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PayoutsApplication {
  public static void main(String[] args) {
    SpringApplication.run(PayoutsApplication.class, args);
  }
}
