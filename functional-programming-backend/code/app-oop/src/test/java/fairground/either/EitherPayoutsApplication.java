package fairground.either;

import fairground.oop.Payout;
import fairground.oop.PayoutController;
import fairground.oop.PayoutsApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** app-oop with EitherPayoutService in place of the first transaction. */
@Configuration
@EnableAutoConfiguration
@EntityScan(basePackageClasses = Payout.class)
@EnableJpaRepositories(basePackageClasses = Payout.class)
@ComponentScan(
    basePackageClasses = {Payout.class, EitherPayoutService.class},
    excludeFilters = @ComponentScan.Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {PayoutsApplication.class, PayoutController.class}))
public class EitherPayoutsApplication {
  public static void main(String[] args) {
    SpringApplication.run(EitherPayoutsApplication.class, args);
  }
}
