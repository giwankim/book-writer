package fairground.zio.labs

import fairground.zio.*
import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.time.{Instant, ZoneOffset}
import javax.sql.DataSource
import zio.*

/** The real services, plus a way to look at the bank and the tables from outside. */
object Lab {
  private val bankUrl = sys.env.getOrElse("BANK_URL", "http://localhost:9093")
  private val http = HttpClient.newHttpClient()

  val db: ULayer[DataSource] =
    JdbcPayoutStore.dataSource(sys.env.getOrElse("FAIRGROUND_DB", "fairground_zio"))
  val store: ULayer[PayoutStore] = db >>> JdbcPayoutStore.layer
  val bank: ULayer[BankClient] = HttpBankClient.layer(bankUrl)

  /** Runs an effect as if the time were fixed. */
  def at[R, E, A](time: String)(effect: ZIO[R, E, A]): ZIO[R, E, A] = {
    val fixed = java.time.Clock.fixed(Instant.parse(time), ZoneOffset.UTC)
    ZIO.withClock(Clock.ClockJava(fixed))(effect)
  }

  def askBank(method: String, path: String, body: String = ""): UIO[String] =
    ZIO.attemptBlocking {
      val request = HttpRequest.newBuilder(URI.create(bankUrl + path))
        .method(method, HttpRequest.BodyPublishers.ofString(body)).build()
      http.send(request, HttpResponse.BodyHandlers.ofString()).body()
    }.orDie

  val stats: UIO[String] = askBank("GET", "/_stats")

  def untilAttempts(n: Int): UIO[Unit] =
    stats.delay(5.millis).repeatUntil(_.contains(s"\"attempts\":$n,")).unit

  def sql(query: String): UIO[String] = ZIO.scoped {
    for {
      connection <- ZIO.fromAutoCloseable(ZIO.attemptBlocking(source.getConnection))
      answer <- ZIO.attemptBlocking {
                  val rows = connection.createStatement().executeQuery(query)
                  if (rows.next()) rows.getString(1) else "no row"
                }
    } yield answer
  }.orDie

  private lazy val source = Unsafe.unsafe { implicit unsafe =>
    Runtime.default.unsafe.run(ZIO.service[DataSource].provide(db)).getOrThrow()
  }

  def say(text: String): UIO[Unit] = ZIO.succeed(println(text))
}
