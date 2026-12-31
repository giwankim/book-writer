package fairground.either;

import static fairground.oop.PayoutService.MINIMUM_CENTS;
import static io.vavr.control.Either.left;
import static io.vavr.control.Either.right;

import fairground.either.PayoutRefused.BelowMinimum;
import fairground.either.PayoutRefused.InsufficientBalance;
import fairground.either.PayoutRefused.MonthlyLimitExceeded;
import fairground.either.PayoutRefused.PayoutIdReused;
import fairground.either.PayoutRefused.SellerNotFound;
import fairground.either.PayoutRefused.SellerSuspended;
import fairground.oop.FeePolicy;
import fairground.oop.Payout;
import fairground.oop.PayoutCommand;
import fairground.oop.PayoutReceipt;
import fairground.oop.PayoutRepository;
import fairground.oop.Seller;
import fairground.oop.SellerRepository;
import io.vavr.control.Either;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** BROKEN ON PURPOSE. PayoutService with each throw turned into a returned Left. */
@Service
public class EitherPayoutService {
  private final SellerRepository sellers;
  private final PayoutRepository payouts;
  private final FeePolicy fees;
  private final Clock clock;

  public EitherPayoutService(SellerRepository sellers, PayoutRepository payouts,
                             FeePolicy fees, Clock clock) {
    this.sellers = sellers;
    this.payouts = payouts;
    this.fees = fees;
    this.clock = clock;
  }

  @Transactional
  public Either<PayoutRefused, PayoutReceipt> open(PayoutCommand command) {
    String sellerId = command.sellerId();
    long amount = command.amountCents();
    Optional<Seller> found = sellers.findByIdForUpdate(sellerId);
    if (found.isEmpty())
      return left(new SellerNotFound(sellerId));
    Seller seller = found.get();

    Optional<Payout> earlier = payouts.findById(command.payoutId());
    if (earlier.isPresent()) {
      if (!earlier.get().matches(command))
        return left(new PayoutIdReused(command.payoutId()));
      return right(new PayoutReceipt(earlier.get(), false));
    }

    if (!seller.isActive())
      return left(new SellerSuspended(sellerId));
    if (amount < MINIMUM_CENTS)
      return left(new BelowMinimum(MINIMUM_CENTS, amount));
    if (amount > seller.getAvailableCents())
      return left(
          new InsufficientBalance(seller.getAvailableCents(), amount));
    seller.reserve(amount);

    Instant now = clock.instant();
    long limit = seller.getMonthlyLimitCents();
    long used = payouts.usedInMonthOf(now, sellerId);
    if (used + amount > limit)
      return left(new MonthlyLimitExceeded(limit, used, amount));

    var payout = new Payout(command, fees.feeFor(amount), now);
    return right(new PayoutReceipt(payouts.save(payout), true));
  }
}
