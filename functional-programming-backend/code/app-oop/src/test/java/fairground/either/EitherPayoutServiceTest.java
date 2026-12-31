package fairground.either;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fairground.either.PayoutRefused.MonthlyLimitExceeded;
import fairground.oop.FeePolicy;
import fairground.oop.PayoutCommand;
import fairground.oop.PayoutRepository;
import fairground.oop.PayoutStatus;
import fairground.oop.Seller;
import fairground.oop.SellerRepository;
import fairground.oop.SellerStatus;
import fairground.oop.Tier;
import io.vavr.control.Either;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** These pass. The balance they never look at is the one that goes missing. */
@ExtendWith(MockitoExtension.class)
class EitherPayoutServiceTest {
  static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000480");

  @Mock SellerRepository sellers;
  @Mock PayoutRepository payouts;
  @Mock FeePolicy fees;
  @Mock Clock clock;
  @InjectMocks EitherPayoutService service;

  static PayoutCommand command(String sellerId) {
    return new PayoutCommand(ID, sellerId, 48_000, "December kiln fund");
  }

  @Test void refusesToGoOverTheMonthlyLimit() {
    var ines = new Seller("S-1001", "Ines Moreau Ceramics",
        SellerStatus.ACTIVE, Tier.STARTER, 124_000);
    when(sellers.findByIdForUpdate("S-1001")).thenReturn(Optional.of(ines));
    when(clock.instant()).thenReturn(NOW);
    when(payouts.usedInMonthOf(NOW, "S-1001")).thenReturn(470_000L);

    var result = service.open(command("S-1001"));

    assertEquals(
        Either.left(new MonthlyLimitExceeded(500_000, 470_000, 48_000)), result);
    verify(payouts, never()).save(any());
  }

  @Test void approvesASmallPayout() {
    var tomas = new Seller("S-1002", "Tomas Okafor Prints",
        SellerStatus.ACTIVE, Tier.ESTABLISHED, 850_000);
    when(sellers.findByIdForUpdate("S-1002")).thenReturn(Optional.of(tomas));
    when(clock.instant()).thenReturn(NOW);
    when(fees.feeFor(48_000)).thenReturn(480L);
    when(payouts.save(any())).then(returnsFirstArg());

    var receipt = service.open(command("S-1002")).get();

    assertEquals(PayoutStatus.APPROVED, receipt.payout().getStatus());
  }
}
