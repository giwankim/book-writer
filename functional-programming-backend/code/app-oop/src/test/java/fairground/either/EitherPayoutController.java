package fairground.either;

import fairground.either.PayoutRefused.BelowMinimum;
import fairground.either.PayoutRefused.InsufficientBalance;
import fairground.either.PayoutRefused.MonthlyLimitExceeded;
import fairground.either.PayoutRefused.PayoutIdReused;
import fairground.either.PayoutRefused.SellerNotFound;
import fairground.either.PayoutRefused.SellerSuspended;
import fairground.oop.BelowMinimumException;
import fairground.oop.InsufficientBalanceException;
import fairground.oop.MonthlyLimitExceededException;
import fairground.oop.PayoutController;
import fairground.oop.PayoutIdReusedException;
import fairground.oop.PayoutProcessor;
import fairground.oop.PayoutRequest;
import fairground.oop.PayoutResponse;
import fairground.oop.SellerNotFoundException;
import fairground.oop.SellerSuspendedException;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class EitherPayoutController {
  private final EitherPayoutService payouts;
  private final PayoutProcessor processor;

  EitherPayoutController(EitherPayoutService payouts, PayoutProcessor processor) {
    this.payouts = payouts;
    this.processor = processor;
  }

  @PostMapping("/sellers/{sellerId}/payouts")
  ResponseEntity<PayoutResponse> request(
      @PathVariable String sellerId, @Valid @RequestBody PayoutRequest request) {
    var opened = payouts.open(request.toCommand(sellerId))
        .getOrElseThrow(EitherPayoutController::toException);
    return PayoutController.respond(processor.sendIfNew(opened));
  }

  /** The transaction is over by now: this only reuses the app's problem+json. */
  private static RuntimeException toException(PayoutRefused refused) {
    return switch (refused) {
      case SellerNotFound(var id) -> new SellerNotFoundException(id);
      case PayoutIdReused(var id) -> new PayoutIdReusedException(id);
      case SellerSuspended(var id) -> new SellerSuspendedException(id);
      case BelowMinimum(var min, var asked) -> new BelowMinimumException(min, asked);
      case InsufficientBalance(var left, var asked) ->
          new InsufficientBalanceException(left, asked);
      case MonthlyLimitExceeded(var limit, var used, var asked) ->
          new MonthlyLimitExceededException(limit, used, asked);
    };
  }
}
