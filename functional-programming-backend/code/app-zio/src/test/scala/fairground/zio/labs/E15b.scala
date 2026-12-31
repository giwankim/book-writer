package fairground.zio.labs

import fairground.zio.Samples.*
import fairground.zio.domain.*
import zio.*

object E15b extends ZIOAppDefault {
  def opened(seller: Seller, amount: String): IO[PayoutRefused, Payout.Opened] =
    ZIO.fromEither(decide(request(seller, amount), seller, usd("0"), Now))

  // Handles one refusal. The others stay in the type.
  def explainBalance(
      payout: IO[PayoutRefused, Payout.Opened]
  ): IO[PayoutRefused, String] =
    payout.map(p => s"opened, fee ${p.details.fee}").catchSome {
      case PayoutRefused.InsufficientBalance(available, _) =>
        ZIO.succeed(s"only $available available")
    }

  // Handles every refusal. Nothing is left, and the type says so: UIO.
  def explain(payout: IO[PayoutRefused, Payout.Opened]): UIO[String] =
    explainBalance(payout).catchAll(refused => ZIO.succeed(s"refused: $refused"))

  // A bug: Money cannot go below zero, and nobody checked. The type does not mention it.
  val buggy: IO[PayoutRefused, Money] =
    opened(Tomas, "480.00").map(p => usd("60.00") - p.details.amount)

  def run =
    for {
      _ <- Console.printLine("== decide, lifted with ZIO.fromEither")
      _ <- show("Tomas,   $480.00", opened(Tomas, "480.00").map(_.details.net))
      _ <- show("Candles, $480.00", opened(Candles, "480.00"))
      _ <- Console.printLine("== catchSome handles one refusal")
      _ <- show("Candles, $480.00", explainBalance(opened(Candles, "480.00")))
      _ <- show("Tomas,   $5.00", explainBalance(opened(Tomas, "5.00")))
      _ <- Console.printLine("== catchAll handles all of them")
      _ <- show("Tomas,   $5.00", explain(opened(Tomas, "5.00")))
      _ <- Console.printLine("== a defect goes past catchAll")
      _ <- show("$60 - $480", buggy.catchAll(_ => ZIO.succeed("caught")))
      _ <- show("same, catchAllDefect",
             buggy.catchAllDefect(d => ZIO.succeed(d.getMessage)))
    } yield ()

  private def show(label: String, effect: IO[Any, Any]): UIO[Unit] =
    effect.exit.flatMap { exit =>
      val text = exit.foldExit(
        cause => cause.failureOption match {
          case Some(e) => s"Fail    $e"
          case None    => s"Die     ${cause.defects.mkString}"
        },
        value => s"Success $value"
      )
      Console.printLine(s"${label.padTo(22, ' ')}$text").orDie
    }
}
