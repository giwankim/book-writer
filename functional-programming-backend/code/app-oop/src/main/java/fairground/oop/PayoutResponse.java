package fairground.oop;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PayoutResponse(
    UUID payoutId, String sellerId, PayoutStatus status,
    String amount, String fee, String net, String bankReference) {
  public static PayoutResponse of(Payout payout) {
    return new PayoutResponse(
        payout.getId(), payout.getSellerId(), payout.getStatus(),
        Dollars.format(payout.getAmountCents()),
        Dollars.format(payout.getFeeCents()),
        Dollars.format(payout.getNetCents()),
        payout.getBankReference());
  }
}
