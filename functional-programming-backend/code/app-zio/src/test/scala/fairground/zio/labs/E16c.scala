package fairground.zio.labs

import java.sql.DriverManager
import zio.*

object E16c extends ZIOAppDefault {
  def threeSeconds(): String = {
    Thread.sleep(3_000)
    "finished"
  }

  /** Postgres does the waiting; our thread sits in a socket read. */
  def threeSecondQuery(): String = {
    val db = sys.env("FAIRGROUND_DB")
    val url = s"jdbc:postgresql://localhost:5433/$db"
    val connection =
      DriverManager.getConnection(url, "fairground", "fairground")
    try {
      connection.createStatement().execute("select pg_sleep(3)")
      "finished"
    } finally connection.close()
  }

  def run =
    for {
      _ <- Console.printLine("a three-second call, a two-second limit")
      _ <- measure("no limit", ZIO.attemptBlocking(threeSeconds()).asSome)
      _ <- measure("attemptBlocking", ZIO.attemptBlocking(threeSeconds()).timeout(2.seconds))
      _ <- measure("attemptBlocking.disconnect",
             ZIO.attemptBlocking(threeSeconds()).disconnect.timeout(2.seconds))
      _ <- measure("attemptBlockingInterrupt",
             ZIO.attemptBlockingInterrupt(threeSeconds()).timeout(2.seconds))
      _ <- Console.printLine("the same limit around a three-second JDBC query")
      _ <- measure("attemptBlocking",
             ZIO.attemptBlocking(threeSecondQuery()).timeout(2.seconds))
      _ <- measure("attemptBlockingInterrupt",
             ZIO.attemptBlockingInterrupt(threeSecondQuery()).timeout(2.seconds))
    } yield ()

  private def measure(label: String, call: Task[Option[String]]): Task[Unit] =
    call.timed.flatMap { case (elapsed, answer) =>
      val seconds = f"${elapsed.toMillis / 1000.0}%.2f"
      Console.printLine(s"  ${label.padTo(27, ' ')} back after $seconds s with $answer")
    }
}
