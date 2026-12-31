package fairground.core;

import java.time.Instant;
import java.util.stream.Stream;

/** The payout rules. Everything here depends only on its arguments. */
public final class Payouts {
  public static final Money MINIMUM = Money.ofCents(1_000);
  public static final Money REVIEW_FROM = Money.ofCents(200_000);
  private static final long MIN_FEE = 50;
  private static final long MAX_FEE = 2_000;

  private Payouts() {}

  /** One percent, rounded half up to the cent, between $0.50 and $20.00. */
  public static Money feeFor(Money amount) {
    return Money.ofCents(Math.clamp((amount.cents() + 50) / 100, MIN_FEE, MAX_FEE));
  }

  public static Result<PayoutRefused, PayoutRequest> parseRequest(String sellerId, RawPayoutRequest raw) {
    var id = PayoutId.parse(raw.payoutId());
    var amount = Money.parse(raw.amount());
    var memo = Memo.parse(raw.memo());
    if (id instanceof Result.Ok<FieldError, PayoutId>(var i)
        && amount instanceof Result.Ok<FieldError, Money>(var a)
        && memo instanceof Result.Ok<FieldError, Memo>(var m))
      return Result.ok(new PayoutRequest(i, new SellerId(sellerId), a, m));
    return Result.err(new PayoutRefused.InvalidRequest(
        Stream.of(id, amount, memo)
            .flatMap(r -> r.fold(Stream::of, ok -> Stream.<FieldError>empty()))
            .toList()));
  }

  public static Result<PayoutRefused, Payout.Opened> decide(
      PayoutRequest request, Seller seller, Money usedThisMonth, Instant now) {
    Money amount = request.amount();
    Money limit = seller.tier().monthlyLimit();

    if (seller.status() != SellerStatus.ACTIVE)
      return Result.err(new PayoutRefused.SellerSuspended(seller.id()));
    if (amount.compareTo(MINIMUM) < 0)
      return Result.err(new PayoutRefused.BelowMinimum(MINIMUM, amount));
    if (amount.compareTo(seller.available()) > 0)
      return Result.err(new PayoutRefused.InsufficientBalance(seller.available(), amount));
    if (usedThisMonth.plus(amount).compareTo(limit) > 0)
      return Result.err(new PayoutRefused.MonthlyLimitExceeded(limit, usedThisMonth, amount));

    var details = new PayoutDetails(
        request.payoutId(), seller.id(), amount, feeFor(amount), request.memo(), now);
    return Result.ok(amount.compareTo(REVIEW_FROM) >= 0
        ? new Payout.InReview(details)
        : new Payout.Approved(details, now));
  }

  public static Payout.Approved approve(Payout.InReview payout, Instant now) {
    return new Payout.Approved(payout.details(), now);
  }

  public static Payout.Rejected reject(Payout.InReview payout, String reason, Instant now) {
    return new Payout.Rejected(payout.details(), reason, now);
  }

  public static Payout.Settled settle(Payout.Approved payout, BankOutcome outcome, Instant now) {
    return switch (outcome) {
      case BankOutcome.Accepted(var reference) ->
          new Payout.Paid(payout.details(), payout.approvedAt(), reference, now);
      case BankOutcome.Declined(var code) ->
          new Payout.Failed(payout.details(), payout.approvedAt(), code, now);
    };
  }
}
