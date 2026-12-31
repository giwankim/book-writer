package fairground.oop;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends again, under the same key, what the bank never answered. */
@Component
public class StuckPayoutJob {
  private static final Logger log = LoggerFactory.getLogger(StuckPayoutJob.class);
  private static final Duration STUCK_AFTER = Duration.ofMinutes(1);
  private static final int AT_ONCE = 3;

  private final PayoutRepository payouts;
  private final PayoutProcessor processor;
  private final Clock clock;

  public StuckPayoutJob(PayoutRepository payouts, PayoutProcessor processor,
                        Clock clock) {
    this.payouts = payouts;
    this.processor = processor;
    this.clock = clock;
  }

  @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
  public void resendStuck() {
    List<Payout> stuck = payouts.findByStatusAndApprovedAtBefore(
        PayoutStatus.APPROVED, clock.instant().minus(STUCK_AFTER));
    try (var pool = Executors.newFixedThreadPool(AT_ONCE)) {
      for (Payout payout : stuck) pool.submit(() -> resend(payout));
    }
  }

  private void resend(Payout payout) {
    try {
      processor.send(payout);
    } catch (RuntimeException e) {
      log.error("Could not resend payout {}", payout.getId(), e);
    }
  }
}
