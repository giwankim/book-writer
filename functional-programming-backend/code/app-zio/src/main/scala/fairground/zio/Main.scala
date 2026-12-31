package fairground.zio

import java.time.{Instant, ZoneOffset}
import zio.*
import zio.http.Server

object Main extends ZIOAppDefault {
  private def env(name: String, default: String): String =
    sys.env.getOrElse(name, default)

  /** The system clock, unless FAIRGROUND_NOW fixes it. Sleeping stays real. */
  override val bootstrap: ULayer[Unit] =
    ZLayer.scoped(ZIO.foreachDiscard(sys.env.get("FAIRGROUND_NOW")) { now =>
      val fixed = java.time.Clock.fixed(Instant.parse(now), ZoneOffset.UTC)
      ZIO.withClockScoped(Clock.ClockJava(fixed))
    })

  /** One bad sweep is logged; the next one still runs. */
  private val sweep: URIO[PayoutStore & BankClient, Long] =
    resendStuck
      .catchAllCause(cause => ZIO.logErrorCause("resendStuck", cause))
      .repeat(Schedule.spaced(1.minute))

  private val serve: URIO[PayoutStore & BankClient & Server, Nothing] =
    Server.serve(PayoutApi.routes)

  /** The scope stops the sweep before the layers are released. */
  val run: Task[Nothing] =
    ZIO.scoped(sweep.forkScoped *> serve).provide(
      Server.defaultWithPort(env("PORT", "8083").toInt),
      HttpBankClient.layer(env("BANK_URL", "http://localhost:9090")),
      JdbcPayoutStore.layer,
      JdbcPayoutStore.dataSource(env("FAIRGROUND_DB", "fairground"))
    )
}
