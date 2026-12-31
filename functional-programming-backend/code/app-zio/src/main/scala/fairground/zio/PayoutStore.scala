package fairground.zio

import fairground.zio.domain.*
import java.time.Instant
import zio.*

trait PayoutStore {

  /** Commits a success. Rolls back a failure, a defect or an interruption. */
  def transaction[E, A](work: PayoutTx => IO[E, A]): IO[E, A]
}

/** What can be asked of the database, and only inside a transaction. */
trait PayoutTx {
  def lockSeller(id: SellerId): UIO[Option[Seller]]
  def findPayout(id: PayoutId): UIO[Option[Payout]]
  def usedSince(id: SellerId, from: Instant, until: Instant): UIO[Money]
  def insert(payout: Payout.Opened): UIO[Unit]
  def update(payout: Payout): UIO[Unit]
  def save(seller: Seller): UIO[Unit]
  def stuckApproved(before: Instant): UIO[List[Payout.Approved]]
}
