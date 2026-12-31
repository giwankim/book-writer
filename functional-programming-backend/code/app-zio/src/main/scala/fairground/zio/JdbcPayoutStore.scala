package fairground.zio

import fairground.zio.domain.*
import java.sql.{Connection, PreparedStatement, ResultSet}
import java.time.{Instant, OffsetDateTime, ZoneOffset}
import java.util.UUID
import javax.sql.DataSource
import org.postgresql.ds.PGSimpleDataSource
import zio.*

final class JdbcPayoutStore(db: DataSource) extends PayoutStore {
  def transaction[E, A](work: PayoutTx => IO[E, A]): IO[E, A] =
    inTransaction(db)(connection => work(JdbcPayoutTx(connection)))
}

object JdbcPayoutStore {
  val layer: URLayer[DataSource, PayoutStore] = ZLayer.fromFunction(JdbcPayoutStore(_))

  /** A new connection each time. A service with real traffic would put a pool here. */
  def dataSource(database: String): ULayer[DataSource] = ZLayer.succeed {
    val source = PGSimpleDataSource()
    source.setUrl(s"jdbc:postgresql://localhost:5433/$database")
    source.setUser("fairground")
    source.setPassword("fairground")
    source
  }
}

final class JdbcPayoutTx(connection: Connection) extends PayoutTx {

  def lockSeller(id: SellerId): UIO[Option[Seller]] =
    query("select * from sellers where id = ? for update", id.value)(readSeller)
      .map(_.headOption)

  def findPayout(id: PayoutId): UIO[Option[Payout]] =
    query("select * from payouts where id = ?", id.value)(readPayout).map(_.headOption)

  def usedSince(id: SellerId, from: Instant, until: Instant): UIO[Money] =
    query(
      """select coalesce(sum(amount_cents), 0) from payouts
         where seller_id = ? and requested_at >= ? and requested_at < ?
           and status not in ('REJECTED', 'FAILED')""",
      id.value, from, until
    )(row => Money.ofCents(row.getLong(1))).map(_.head)

  def insert(payout: Payout.Opened): UIO[Unit] = {
    val row = PayoutRow.of(payout)
    val d = payout.details
    update(
      """insert into payouts (id, seller_id, status, amount_cents, fee_cents, memo,
           requested_at, approved_at, closed_at, bank_reference, reason)
         values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
      d.id.value, d.sellerId.value, row.status, d.amount.cents, d.fee.cents, d.memo.text,
      d.requestedAt, row.approvedAt, row.closedAt, row.bankReference, row.reason
    )
  }

  def update(payout: Payout): UIO[Unit] = {
    val row = PayoutRow.of(payout)
    update(
      """update payouts set status = ?, approved_at = ?, closed_at = ?,
           bank_reference = ?, reason = ? where id = ?""",
      row.status, row.approvedAt, row.closedAt, row.bankReference, row.reason,
      payout.details.id.value
    )
  }

  def save(seller: Seller): UIO[Unit] =
    update(
      "update sellers set available_cents = ? where id = ?",
      seller.available.cents, seller.id.value
    )

  def stuckApproved(before: Instant): UIO[List[Payout.Approved]] =
    query(
      """select * from payouts where status = 'APPROVED' and approved_at <= ?
         order by approved_at, id""",
      before
    )(readPayout).map(_.collect { case approved: Payout.Approved => approved })

  private def query[A](sql: String, args: Any*)(read: ResultSet => A): UIO[List[A]] =
    statement(sql, args) { prepared =>
      val rows = prepared.executeQuery()
      Iterator.continually(rows).takeWhile(_.next()).map(read).toList
    }

  private def update(sql: String, args: Any*): UIO[Unit] =
    statement(sql, args)(_.executeUpdate()).unit

  /** Every SQL error is a defect: no caller has anything better to do with it. */
  private def statement[A](sql: String, args: Seq[Any])(
      run: PreparedStatement => A
  ): UIO[A] =
    ZIO.attemptBlocking {
      val prepared = connection.prepareStatement(sql)
      try {
        for ((arg, i) <- args.zipWithIndex) prepared.setObject(i + 1, toSql(arg))
        run(prepared)
      } finally prepared.close()
    }.orDie

  private def toSql(arg: Any): Any = arg match {
    case Some(value)      => toSql(value)
    case None             => null
    case instant: Instant => instant.atOffset(ZoneOffset.UTC)
    case other            => other
  }
}

/** The columns whose meaning depends on the status. */
private case class PayoutRow(
    status: String,
    approvedAt: Option[Instant] = None,
    closedAt: Option[Instant] = None,
    bankReference: Option[String] = None,
    reason: Option[String] = None
)

private object PayoutRow {
  def of(payout: Payout): PayoutRow = payout match {
    case Payout.InReview(_)           => PayoutRow("IN_REVIEW")
    case Payout.Approved(_, approved) => PayoutRow("APPROVED", Some(approved))
    case Payout.Rejected(_, reason, closed) =>
      PayoutRow("REJECTED", closedAt = Some(closed), reason = Some(reason))
    case Payout.Paid(_, approved, reference, closed) =>
      PayoutRow("PAID", Some(approved), Some(closed), bankReference = Some(reference))
    case Payout.Failed(_, approved, code, closed) =>
      PayoutRow("FAILED", Some(approved), Some(closed), reason = Some(code))
  }
}

private def readSeller(row: ResultSet): Seller =
  Seller(
    SellerId(row.getString("id")),
    row.getString("name"),
    SellerStatus.valueOf(row.getString("status")),
    Tier.valueOf(row.getString("tier")),
    Money.ofCents(row.getLong("available_cents"))
  )

private def readPayout(row: ResultSet): Payout = {
  def instant(column: String): Instant =
    row.getObject(column, classOf[OffsetDateTime]).toInstant
  def memo: Memo =
    Memo.parse(row.getString("memo"))
      .fold(e => sys.error(s"bad memo: ${e.code}"), identity)
  def reason: String = row.getString("reason")
  def reference: String = row.getString("bank_reference")

  val details = PayoutDetails(
    PayoutId(row.getObject("id", classOf[UUID])),
    SellerId(row.getString("seller_id")),
    Money.ofCents(row.getLong("amount_cents")),
    Money.ofCents(row.getLong("fee_cents")),
    memo,
    instant("requested_at")
  )
  row.getString("status") match {
    case "IN_REVIEW" => Payout.InReview(details)
    case "APPROVED"  => Payout.Approved(details, instant("approved_at"))
    case "REJECTED"  => Payout.Rejected(details, reason, instant("closed_at"))
    case "PAID" =>
      Payout.Paid(details, instant("approved_at"), reference, instant("closed_at"))
    case "FAILED" =>
      Payout.Failed(details, instant("approved_at"), reason, instant("closed_at"))
    case unknown => sys.error(s"unknown payout status: $unknown")
  }
}
