package fairground.core;

import java.time.Instant;

public sealed interface Payout {
  PayoutDetails details();

  /** What a decision can produce. */
  sealed interface Opened extends Payout {}
  /** What a bank's answer can produce. */
  sealed interface Settled extends Payout {}

  record InReview(PayoutDetails details) implements Opened {}
  record Approved(PayoutDetails details, Instant approvedAt) implements Opened {}
  record Rejected(PayoutDetails details, String reason, Instant closedAt) implements Payout {}
  record Paid(PayoutDetails details, Instant approvedAt, String bankReference, Instant closedAt)
      implements Settled {}
  record Failed(PayoutDetails details, Instant approvedAt, String code, Instant closedAt)
      implements Settled {}
}
