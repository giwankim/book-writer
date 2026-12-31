package fairground.bench

import java.time.Instant
import java.util.UUID
import zio.*
import fairground.zio.domain.*

/** The same decision, run through the ZIO runtime. Called from JMH. */
object ZioDecision {
  private def some[A](parsed: Either[FieldError, A]): A =
    parsed.getOrElse(throw new IllegalStateException("bad sample"))

  private val now = Instant.parse("2026-12-15T10:00:00Z")
  private val seller = Seller(SellerId("S-1002"), "Tomas Okafor Prints",
    SellerStatus.ACTIVE, Tier.ESTABLISHED, Money.ofCents(850000))

  private def request(cents: Long) = PayoutRequest(
    PayoutId(UUID.fromString("00000000-0000-4000-8000-000000000480")),
    seller.id, Money.ofCents(cents), some(Memo.parse("December kiln fund")))

  private val good = request(48000)
  private val bad = request(500)

  private def program(request: PayoutRequest): UIO[Object] =
    ZIO.fromEither(decide(request, seller, Money.ofCents(0), now))
      .foldZIO(refused => ZIO.succeed(refused), opened => ZIO.succeed(opened))

  private def runNow(work: UIO[Object]): Object =
    Unsafe.unsafe { implicit unsafe =>
      Runtime.default.unsafe.run(work).getOrThrowFiberFailure()
    }

  def accepted(): Object = runNow(program(good))
  def refused(): Object = runNow(program(bad))
}
