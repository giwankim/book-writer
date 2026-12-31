package fairground.oop;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "sellers")
public class Seller {
  @Id private String id;
  private String name;
  @Enumerated(EnumType.STRING) private SellerStatus status;
  @Enumerated(EnumType.STRING) private Tier tier;
  private long availableCents;

  protected Seller() {}

  public Seller(String id, String name, SellerStatus status, Tier tier,
                long availableCents) {
    this.id = id;
    this.name = name;
    this.status = status;
    this.tier = tier;
    this.availableCents = availableCents;
  }

  public void reserve(long cents) {
    if (cents > availableCents)
      throw new InsufficientBalanceException(availableCents, cents);
    availableCents -= cents;
  }

  public void release(long cents) { availableCents += cents; }

  public boolean isActive() { return status == SellerStatus.ACTIVE; }
  public long getMonthlyLimitCents() { return tier.monthlyLimitCents(); }

  public String getId() { return id; }
  public String getName() { return name; }
  public long getAvailableCents() { return availableCents; }
}
