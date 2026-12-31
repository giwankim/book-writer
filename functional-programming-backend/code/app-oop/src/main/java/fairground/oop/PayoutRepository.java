package fairground.oop;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {
  @Query("""
      select coalesce(sum(p.amountCents), 0) from Payout p
      where p.sellerId = :sellerId
        and p.requestedAt >= :from and p.requestedAt < :until
        and p.status not in (REJECTED, FAILED)
      """)
  long sumRequested(String sellerId, Instant from, Instant until);

  /** What the seller has used of the monthly limit, by the UTC calendar. */
  default long usedInMonthOf(Instant now, String sellerId) {
    var month = YearMonth.from(now.atOffset(ZoneOffset.UTC));
    return sumRequested(sellerId,
        month.atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC),
        month.plusMonths(1).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC));
  }

  List<Payout> findByStatusAndApprovedAtBefore(PayoutStatus status, Instant before);
}
