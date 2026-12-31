package fairground.zio.labs

import fairground.zio.*
import fairground.zio.Samples.*
import zio.*

object E16e extends ZIOAppDefault {
  private val balance = Lab.sql("select available_cents from sellers where id = 'S-1002'")

  /** Takes $480.00 out of the balance, then does whatever comes next. */
  private def reserveThen[E](next: IO[E, Unit]): ZIO[PayoutStore, E, Unit] =
    ZIO.serviceWithZIO[PayoutStore](_.transaction { tx =>
      for {
        seller <- tx.lockSeller(Tomas.id).someOrElseZIO(ZIO.dieMessage("no seller"))
        _      <- tx.save(seller.reserve(usd("480.00")))
        _      <- next
      } yield ()
    })

  def run = {
    for {
      _ <- report("before", ZIO.unit)
      _ <- report("the work fails", reserveThen(ZIO.fail("no")))
      _ <- report("the work dies", reserveThen(ZIO.die(RuntimeException("bug"))))
      _ <- report("the work is interrupted", interruptWhenWritten)
      _ <- report("the work succeeds", reserveThen(ZIO.unit))
    } yield ()
  }.provide(Lab.store)

  private val interruptWhenWritten: URIO[PayoutStore, Unit] =
    for {
      written <- Promise.make[Nothing, Unit]
      fiber   <- reserveThen(written.succeed(()) *> ZIO.never).fork
      _       <- written.await
      exit    <- fiber.interrupt
      result  <- ZIO.done(exit)
    } yield result

  private def report(label: String, effect: ZIO[PayoutStore, Any, Unit]) =
    for {
      exit  <- effect.exit
      cents <- balance
      ending = exit match {
                 case Exit.Success(_)                       => "Success"
                 case Exit.Failure(c) if c.isInterrupted    => "Interrupted"
                 case Exit.Failure(c) if c.isDie            => "Die"
                 case Exit.Failure(_)                       => "Fail"
               }
      _ <- Lab.say(s"${label.padTo(25, ' ')}${ending.padTo(13, ' ')}balance $cents")
    } yield ()
}
