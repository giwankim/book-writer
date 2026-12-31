package fairground.oop;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PayoutController {
  private final PayoutProcessor processor;

  public PayoutController(PayoutProcessor processor) { this.processor = processor; }

  @PostMapping("/sellers/{sellerId}/payouts")
  public ResponseEntity<PayoutResponse> request(
      @PathVariable String sellerId, @Valid @RequestBody PayoutRequest request) {
    return respond(processor.process(request.toCommand(sellerId)));
  }

  public static ResponseEntity<PayoutResponse> respond(PayoutReceipt receipt) {
    return ResponseEntity.status(statusOf(receipt))
        .body(PayoutResponse.of(receipt.payout()));
  }

  private static HttpStatus statusOf(PayoutReceipt receipt) {
    if (!receipt.created()) return HttpStatus.OK;
    return switch (receipt.payout().getStatus()) {
      case IN_REVIEW, APPROVED -> HttpStatus.ACCEPTED;
      case PAID, FAILED, REJECTED -> HttpStatus.CREATED;
    };
  }
}
