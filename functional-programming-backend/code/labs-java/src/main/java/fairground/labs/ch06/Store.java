package fairground.labs.ch06;

import fairground.core.Money;
import fairground.core.Seller;
import fairground.core.SellerId;
import java.time.Instant;
import java.util.Optional;

interface Store {
  class DatabaseDown extends RuntimeException {}

  Optional<Seller> findSeller(SellerId id);
  Money usedThisMonth(SellerId id, Instant now);
}
