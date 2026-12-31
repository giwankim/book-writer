package fairground.labs.ch05;

import java.time.Instant;
import java.util.UUID;

/** One type for all five states. Null means "not in this state", we hope. */
public record PayoutRow(
    UUID id, String sellerId, Status status,
    Long amountCents, Long feeCents, String memo, Instant requestedAt,
    Instant approvedAt, Instant closedAt, String bankReference, String reason) {
  public enum Status { IN_REVIEW, APPROVED, REJECTED, PAID, FAILED }
}
