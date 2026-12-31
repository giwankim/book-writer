package fairground.oop;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SellerRepository extends JpaRepository<Seller, String> {
  /** Locks the row, so that one seller's payouts are decided one at a time. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Seller s where s.id = :id")
  Optional<Seller> findByIdForUpdate(String id);
}
