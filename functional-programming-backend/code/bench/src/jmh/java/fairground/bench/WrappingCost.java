package fairground.bench;

import fairground.core.*;
import java.sql.*;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
public class WrappingCost {
  private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
  private final Seller seller = new Seller(new SellerId("S-1002"), "Tomas Okafor Prints",
      SellerStatus.ACTIVE, Tier.ESTABLISHED, Money.ofCents(850_000));
  private final Money used = Money.ofCents(0);
  private final PayoutRequest good = request(48_000);
  private final PayoutRequest bad = request(500);

  private PayoutRequest request(long cents) {
    return new PayoutRequest(
        new PayoutId(UUID.fromString("00000000-0000-4000-8000-000000000480")),
        seller.id(), Money.ofCents(cents), new Memo("December kiln fund"));
  }

  private Object caught(int depth) {
    try {
      return Throwing.decideAt(depth, bad, seller, used, NOW);
    } catch (Throwing.Refused refused) {
      return refused;
    }
  }

  @Benchmark public Object accepted_exceptions() { return Throwing.decide(good, seller, used, NOW); }
  @Benchmark public Object accepted_result() { return Payouts.decide(good, seller, used, NOW); }
  @Benchmark public Object accepted_zio() { return ZioDecision.accepted(); }
  @Benchmark public Object refused_exceptions() { return caught(0); }
  @Benchmark public Object refused_exceptions_100_frames_deeper() { return caught(100); }
  @Benchmark public Object refused_result() { return Payouts.decide(bad, seller, used, NOW); }
  @Benchmark public Object refused_zio() { return ZioDecision.refused(); }

  @State(Scope.Thread)
  public static class Db {
    Connection connection;
    PreparedStatement select;

    @Setup public void open() throws SQLException {
      connection = DriverManager.getConnection(
          "jdbc:postgresql://localhost:5433/fairground", "fairground", "fairground");
      select = connection.prepareStatement("select available_cents from sellers where id = ?");
    }

    @TearDown public void close() throws SQLException { connection.close(); }
  }

  @Benchmark public long one_row_from_postgres(Db db) throws SQLException {
    db.select.setString(1, "S-1002");
    try (var row = db.select.executeQuery()) {
      row.next();
      return row.getLong(1);
    }
  }
}
