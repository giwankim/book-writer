package fairground.zio.labs

import fairground.zio.*
import fairground.zio.Samples.*
import fairground.zio.labs.Lab.*
import zio.*

object E16b extends ZIOAppDefault {
  private val status = sql(
    """select status || ' ' || coalesce(bank_reference, '-') from payouts
       where id::text like '%0480'"""
  )

  def run = Lab.at("2026-12-15T10:00:00Z") {
    for {
      _ <- askBank("POST", "/_script", """["slow","slow","slow","slow","slow","slow"]""")

      _     <- say("== interrupt requestPayout while the bank is thinking")
      fiber <- requestPayout(request(Tomas, "480.00")).fork
      _     <- untilAttempts(1)
      _     <- stats.flatMap(s => say(s"in flight   $s"))
      _     <- stop(fiber)
      _     <- stats.flatMap(s => say(s"afterwards  $s"))
      _     <- status.flatMap(s => say(s"payout      $s"))

      _    <- say("== five more sends, each interrupted; the bank allows four sessions")
      bank <- ZIO.service[BankClient]
      _    <- ZIO.foreachDiscard(2 to 6) { n =>
                for {
                  fiber <- bank.send(approved(Tomas, "480.00", s"048$n")).fork
                  _     <- untilAttempts(n)
                  _     <- stop(fiber)
                } yield ()
              }
      _    <- stats.flatMap(s => say(s"afterwards  $s"))

      _ <- askBank("POST", "/_script", "[]")
      _ <- say("== two minutes later")
      n <- Lab.at("2026-12-15T10:02:00Z")(resendStuck)
      _ <- say(s"resendStuck closed $n")
      _ <- status.flatMap(s => say(s"payout      $s"))
      _ <- stats.flatMap(s => say(s"bank        $s"))
    } yield ()
  }.provide(Lab.store, Lab.bank)

  /** The clock is fixed in here, so `timed` would always say zero. */
  private def stop(fiber: Fiber[Any, Any]): UIO[Unit] =
    for {
      start <- ZIO.succeed(java.lang.System.nanoTime())
      exit  <- fiber.interrupt
      end   <- ZIO.succeed(java.lang.System.nanoTime())
      millis = (end - start) / 1_000_000
      _     <- say(s"interrupted: ${exit.isInterrupted}, in $millis ms")
    } yield ()
}
