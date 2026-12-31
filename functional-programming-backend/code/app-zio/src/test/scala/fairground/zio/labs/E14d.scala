package fairground.zio.labs

import fairground.zio.Samples.*
import fairground.zio.domain.*
import zio.*

/** Nobody checked the balance, so reserving $480.00 from $60.00 throws. */
object E14dPlain {
  def requestPayout(seller: Seller, amount: Money): Seller = openPayout(seller, amount)
  def openPayout(seller: Seller, amount: Money): Seller = reserveBalance(seller, amount)
  def reserveBalance(seller: Seller, amount: Money): Seller = seller.reserve(amount)

  def main(args: Array[String]): Unit = {
    val _ = requestPayout(Candles, usd("480.00"))
  }
}

/** Each step hands over to the next and has nothing left to do afterwards. */
object E14dHandOver {
  def requestPayout(seller: Seller, amount: Money): UIO[Seller] =
    ZIO.succeed(seller).flatMap(openPayout(_, amount))
  def openPayout(seller: Seller, amount: Money): UIO[Seller] =
    ZIO.succeed(seller).flatMap(reserveBalance(_, amount))
  def reserveBalance(seller: Seller, amount: Money): UIO[Seller] =
    ZIO.succeed(seller.reserve(amount))
}

/** Each step still has something to do with the answer. */
object E14dComeBack {
  def requestPayout(seller: Seller, amount: Money): UIO[String] =
    for {
      left <- openPayout(seller, amount)
    } yield s"left: $left"
  def openPayout(seller: Seller, amount: Money): UIO[Money] =
    for {
      reserved <- reserveBalance(seller, amount)
    } yield reserved.available
  def reserveBalance(seller: Seller, amount: Money): UIO[Seller] =
    ZIO.succeed(seller.reserve(amount))
}

object E14d extends ZIOAppDefault {
  def run =
    for {
      args <- getArgs
      amount = usd("480.00")
      broken = if (args.contains("handOver"))
                 E14dHandOver.requestPayout(Candles, amount)
               else E14dComeBack.requestPayout(Candles, amount)
      cause <- broken.sandbox.flip
      _     <- if (args.contains("raw"))
                 ZIO.succeed(cause.squash.printStackTrace())
               else Lab.say(cause.prettyPrint)
    } yield ()
}
