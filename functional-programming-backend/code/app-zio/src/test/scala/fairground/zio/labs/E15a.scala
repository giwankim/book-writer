package fairground.zio.labs

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.duration.Duration as Limit
import scala.concurrent.{Await, Future}
import zio.*

object E15a extends ZIOAppDefault {
  def run =
    for {
      _ <- ZIO.succeed(futures())
      _ <- zios
    } yield ()

  def futures(): Unit = {
    println("Future")
    val greeting = Future(println("  hello from the Future"))
    Await.ready(greeting, Limit.Inf)
    println("  built it, and it has already run")
    Await.ready(greeting, Limit.Inf)
    println("  waited for it again")
  }

  def zios: UIO[Unit] = {
    println("ZIO")
    val greeting = ZIO.succeed(println("  hello from ZIO"))
    println("  built it, and nothing has happened")

    for {
      _ <- greeting
      _ <- ZIO.succeed(println("  ran it"))
      _ <- greeting
      _ <- ZIO.succeed(println("  ran the same value again"))
    } yield ()
  }
}
