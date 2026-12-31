package fairground.zio

import fairground.zio.domain.*
import java.io.IOException
import java.net.URI
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import java.net.http.{HttpClient, HttpRequest}
import java.time.Duration as JavaDuration
import zio.*
import zio.json.*

trait BankClient {
  def send(payout: Payout.Approved): IO[BankUnavailable, BankOutcome]
}

object BankClient {

  /** Waits 100, 200 and 400 ms, then gives up. */
  val backoff = Schedule.exponential(100.millis) && Schedule.recurs(3)

  /** Up to four attempts, each with two seconds to answer. */
  def patiently[A](attempt: IO[BankUnavailable, A]): IO[BankUnavailable, A] =
    attempt
      .timeoutFail(BankUnavailable("no answer in 2 s"))(2.seconds)
      .retry(backoff)
}

final class HttpBankClient(http: HttpClient, baseUrl: String) extends BankClient {
  import HttpBankClient.*

  def send(payout: Payout.Approved): IO[BankUnavailable, BankOutcome] =
    ZIO.scoped {
      session.flatMap(id => BankClient.patiently(transfer(id, payout)))
    }.timeoutFail(BankUnavailable("no answer in 10 s"))(10.seconds)

  /** A session that is closed when the scope ends, however it ends. */
  private def session: ZIO[Scope, BankUnavailable, String] =
    ZIO.acquireRelease(openSession)(id => closeSession(id))

  private def openSession: IO[BankUnavailable, String] =
    call(
      request("/sessions").POST(BodyPublishers.noBody()).timeout(OneCall)
    ).flatMap {
      case Answer(200, body) => read[SessionJson](body).map(_.sessionId)
      case Answer(status, _) => ZIO.fail(BankUnavailable(s"HTTP $status"))
    }

  private def closeSession(id: String): UIO[Unit] =
    call(request(s"/sessions/$id").DELETE().timeout(OneCall)).ignore

  private def transfer(
      sessionId: String,
      payout: Payout.Approved
  ): IO[BankUnavailable, BankOutcome] = {
    val details = payout.details
    val body = TransferJson(details.net.cents, details.memo.text).toJson
    call(
      request(s"/sessions/$sessionId/transfers")
        .header("Idempotency-Key", details.id.toString)
        .POST(BodyPublishers.ofString(body))
    ).flatMap {
      case Answer(200, body) =>
        read[AcceptedJson](body).map(json => BankOutcome.Accepted(json.reference))
      case Answer(422, body) =>
        read[DeclinedJson](body).map(json => BankOutcome.Declined(json.code))
      case Answer(status, _) => ZIO.fail(BankUnavailable(s"HTTP $status"))
    }
  }

  private def request(path: String): HttpRequest.Builder =
    HttpRequest.newBuilder(URI.create(baseUrl + path))

  /** One blocking HTTP call. Interrupting the fiber interrupts the thread. */
  private def call(
      request: HttpRequest.Builder
  ): IO[BankUnavailable, Answer] =
    ZIO.attemptBlockingInterrupt {
      val response = http.send(request.build(), BodyHandlers.ofString())
      Answer(response.statusCode(), response.body())
    }.refineOrDie {
      case e: IOException => BankUnavailable(e.toString)
    }

  private def read[A: JsonDecoder](body: String): IO[BankUnavailable, A] =
    ZIO.fromEither(body.fromJson[A]).mapError(BankUnavailable(_))
}

object HttpBankClient {

  /** Opening and closing are uninterruptible, so they carry a limit of their own. */
  private val OneCall = JavaDuration.ofSeconds(2)

  private case class Answer(status: Int, body: String)
  private case class SessionJson(sessionId: String) derives JsonDecoder
  private case class TransferJson(netCents: Long, memo: String) derives JsonEncoder
  private case class AcceptedJson(reference: String) derives JsonDecoder
  private case class DeclinedJson(code: String) derives JsonDecoder

  /** One HttpClient for the life of the process: requests still use it at shutdown. */
  def layer(baseUrl: String): ULayer[BankClient] =
    ZLayer.succeed(HttpBankClient(HttpClient.newHttpClient(), baseUrl))
}
