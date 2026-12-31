package fairground.oop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PayoutServiceTest {
  static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000480");

  @Mock SellerRepository sellers;
  @Mock PayoutRepository payouts;
  @Mock FeePolicy fees;
  @Mock Clock clock;
  @InjectMocks PayoutService service;

  final Seller ines = new Seller("S-1001", "Ines Moreau Ceramics",
      SellerStatus.ACTIVE, Tier.STARTER, 124_000);
  final Seller tomas = new Seller("S-1002", "Tomas Okafor Prints",
      SellerStatus.ACTIVE, Tier.ESTABLISHED, 850_000);

  static PayoutCommand command(String sellerId, long cents) {
    return new PayoutCommand(ID, sellerId, cents, "December kiln fund");
  }

  @Test void refusesToGoOverTheMonthlyLimit() {
    when(sellers.findByIdForUpdate("S-1001")).thenReturn(Optional.of(ines));
    when(clock.instant()).thenReturn(NOW);
    when(payouts.usedInMonthOf(NOW, "S-1001")).thenReturn(470_000L);

    var refusal = assertThrows(MonthlyLimitExceededException.class,
        () -> service.open(command("S-1001", 48_000)));

    assertEquals(470_000, refusal.used);
    verify(payouts, never()).save(any());
  }

  @Test void approvesASmallPayoutAndReservesTheMoney() {
    when(sellers.findByIdForUpdate("S-1002")).thenReturn(Optional.of(tomas));
    when(clock.instant()).thenReturn(NOW);
    when(fees.feeFor(48_000)).thenReturn(480L);
    when(payouts.save(any())).then(returnsFirstArg());

    var receipt = service.open(command("S-1002", 48_000));

    assertTrue(receipt.created());
    assertEquals(PayoutStatus.APPROVED, receipt.payout().getStatus());
    assertEquals(47_520, receipt.payout().getNetCents());
    assertEquals(802_000, tomas.getAvailableCents());
  }

  @Test void aRepeatedRequestReturnsTheFirstPayout() {
    var first = new Payout(command("S-1002", 48_000), 480, NOW);
    when(sellers.findByIdForUpdate("S-1002")).thenReturn(Optional.of(tomas));
    when(payouts.findById(ID)).thenReturn(Optional.of(first));

    assertEquals(new PayoutReceipt(first, false),
        service.open(command("S-1002", 48_000)));
    assertEquals(850_000, tomas.getAvailableCents());
    assertThrows(PayoutIdReusedException.class,
        () -> service.open(command("S-1002", 50_000)));
  }

  @Test void aDeclinedPayoutGivesTheMoneyBackOnce() {
    var sent = new Payout(command("S-1002", 48_000), 480, NOW);
    tomas.reserve(48_000);
    when(sellers.findByIdForUpdate("S-1002")).thenReturn(Optional.of(tomas));
    when(payouts.findById(ID)).thenReturn(Optional.of(sent));
    when(clock.instant()).thenReturn(NOW);

    service.markFailed(sent, "ACCOUNT_CLOSED");
    service.markFailed(sent, "ACCOUNT_CLOSED");

    assertEquals(PayoutStatus.FAILED, sent.getStatus());
    assertEquals(850_000, tomas.getAvailableCents());
  }
}
