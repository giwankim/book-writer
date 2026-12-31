package fairground.oop;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "payouts")
public class Payout implements Persistable<UUID> {
  private static final long REVIEW_FROM_CENTS = 200_000;

  @Id private UUID id;
  private String sellerId;
  @Enumerated(EnumType.STRING) private PayoutStatus status;
  private long amountCents;
  private long feeCents;
  private String memo;
  private Instant requestedAt;
  private Instant approvedAt;
  private Instant closedAt;
  private String bankReference;
  private String reason;

  // The client chooses the id, so Spring Data cannot tell a new row by a missing one.
  @Transient private boolean stored;

  protected Payout() {}

  public Payout(PayoutCommand command, long feeCents, Instant now) {
    this.id = command.payoutId();
    this.sellerId = command.sellerId();
    this.amountCents = command.amountCents();
    this.feeCents = feeCents;
    this.memo = command.memo();
    this.requestedAt = now;
    if (amountCents >= REVIEW_FROM_CENTS) {
      this.status = PayoutStatus.IN_REVIEW;
    } else {
      this.status = PayoutStatus.APPROVED;
      this.approvedAt = now;
    }
  }

  public void markPaid(String bankReference, Instant now) {
    requireApproved();
    this.status = PayoutStatus.PAID;
    this.bankReference = bankReference;
    this.closedAt = now;
  }

  public void markFailed(String reason, Instant now) {
    requireApproved();
    this.status = PayoutStatus.FAILED;
    this.reason = reason;
    this.closedAt = now;
  }

  private void requireApproved() {
    if (!isApproved()) throw new IllegalStateException("payout " + id + " is " + status);
  }

  public boolean isApproved() { return status == PayoutStatus.APPROVED; }

  public boolean matches(PayoutCommand command) {
    return sellerId.equals(command.sellerId())
        && amountCents == command.amountCents()
        && memo.equals(command.memo());
  }

  @PostPersist @PostLoad void markStored() { stored = true; }
  @Override public boolean isNew() { return !stored; }
  @Override public UUID getId() { return id; }

  public String getSellerId() { return sellerId; }
  public PayoutStatus getStatus() { return status; }
  public long getAmountCents() { return amountCents; }
  public long getFeeCents() { return feeCents; }
  public long getNetCents() { return amountCents - feeCents; }
  public String getMemo() { return memo; }
  public String getBankReference() { return bankReference; }
}
