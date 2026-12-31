package fairground.labs.ch05;

import fairground.labs.ch05.PayoutRow.Status;
import java.time.Instant;
import java.util.UUID;

public final class Contradictions {
  static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

  static PayoutRow row(Status status, Instant approvedAt, Instant closedAt,
                       String bankReference, String reason) {
    return new PayoutRow(
        UUID.fromString("00000000-0000-4000-8000-000000000480"), "S-1002", status,
        48_000L, 480L, "December kiln fund", NOW,
        approvedAt, closedAt, bankReference, reason);
  }

  static void show(String what, PayoutRow row) {
    System.out.println(what);
    System.out.printf("  %s, closedAt=%s, bankReference=%s, reason=%s%n",
        row.status(), row.closedAt(), row.bankReference(), row.reason());
  }

  public static void main(String[] args) {
    show("paid, but the bank has no record", row(Status.PAID, NOW, NOW, null, null));
    show("still in review, and already closed",
        row(Status.IN_REVIEW, null, NOW, null, null));
    show("rejected without a reason, and sent",
        row(Status.REJECTED, null, NOW, "BNK-000001", null));
  }
}
