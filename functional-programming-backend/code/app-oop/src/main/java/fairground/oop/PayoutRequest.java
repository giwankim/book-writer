package fairground.oop;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PayoutRequest(
    @NotNull(message = "not-a-uuid")
    @Pattern(regexp = "\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}",
        message = "not-a-uuid")
    String payoutId,

    @NotNull(message = "not-a-decimal")
    @Pattern(regexp = "\\d{1,13}(\\.\\d{1,2})?", message = "not-a-decimal")
    String amount,

    @NotBlank(message = "blank")
    @Size(max = 35, message = "too-long")
    String memo) {

  public PayoutCommand toCommand(String sellerId) {
    return new PayoutCommand(
        UUID.fromString(payoutId), sellerId, Dollars.toCents(amount), memo);
  }
}
