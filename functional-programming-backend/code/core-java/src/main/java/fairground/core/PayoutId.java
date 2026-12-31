package fairground.core;

import java.util.UUID;

public record PayoutId(UUID value) {
  public static Result<FieldError, PayoutId> parse(String raw) {
    try {
      var id = UUID.fromString(raw == null ? "" : raw);
      return id.toString().equalsIgnoreCase(raw)
          ? Result.ok(new PayoutId(id))
          : Result.err(new FieldError("payoutId", "not-a-uuid"));
    } catch (IllegalArgumentException notAUuid) {
      return Result.err(new FieldError("payoutId", "not-a-uuid"));
    }
  }
}
