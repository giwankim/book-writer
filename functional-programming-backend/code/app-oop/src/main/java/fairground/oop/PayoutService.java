package fairground.oop;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every change to the database. The bank is never called from here. */
@Service
public class PayoutService {
  public static final long MINIMUM_CENTS = 1_000;

  private final SellerRepository sellers;
  private final PayoutRepository payouts;
  private final FeePolicy fees;
  private final Clock clock;

  public PayoutService(SellerRepository sellers, PayoutRepository payouts,
                       FeePolicy fees, Clock clock) {
    this.sellers = sellers;
    this.payouts = payouts;
    this.fees = fees;
    this.clock = clock;
  }

  @Transactional
  public PayoutReceipt open(PayoutCommand command) {
    String sellerId = command.sellerId();
    long amount = command.amountCents();
    Seller seller = sellers.findByIdForUpdate(sellerId)
        .orElseThrow(() -> new SellerNotFoundException(sellerId));

    Optional<Payout> earlier = payouts.findById(command.payoutId());
    if (earlier.isPresent()) {
      if (!earlier.get().matches(command))
        throw new PayoutIdReusedException(command.payoutId());
      return new PayoutReceipt(earlier.get(), false);
    }

    if (!seller.isActive())
      throw new SellerSuspendedException(sellerId);
    if (amount < MINIMUM_CENTS)
      throw new BelowMinimumException(MINIMUM_CENTS, amount);
    seller.reserve(amount);

    Instant now = clock.instant();
    long limit = seller.getMonthlyLimitCents();
    long used = payouts.usedInMonthOf(now, sellerId);
    if (used + amount > limit)
      throw new MonthlyLimitExceededException(limit, used, amount);

    var payout = new Payout(command, fees.feeFor(amount), now);
    return new PayoutReceipt(payouts.save(payout), true);
  }

  @Transactional
  public Payout markPaid(Payout sent, String bankReference) {
    return close(sent, (payout, seller) ->
        payout.markPaid(bankReference, clock.instant()));
  }

  @Transactional
  public Payout markFailed(Payout sent, String reason) {
    return close(sent, (payout, seller) -> {
      payout.markFailed(reason, clock.instant());
      seller.release(payout.getAmountCents());
    });
  }

  /** Someone else may have closed the payout while we talked to the bank. */
  private Payout close(Payout sent, BiConsumer<Payout, Seller> change) {
    Seller seller = sellers.findByIdForUpdate(sent.getSellerId()).orElseThrow();
    Payout payout = payouts.findById(sent.getId()).orElseThrow();
    if (payout.isApproved()) change.accept(payout, seller);
    return payout;
  }
}
