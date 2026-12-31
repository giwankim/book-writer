package fairground.zio

import fairground.zio.domain.*
import zio.*
import zio.http.*
import zio.json.*
import zio.json.ast.Json

object PayoutApi {
  val routes: Routes[PayoutStore & BankClient, Response] = Routes(
    Method.POST / "sellers" / string("sellerId") / "payouts" ->
      handler { (sellerId: String, request: Request) =>
        request.body.asString.orDie.flatMap(body => post(sellerId, body))
      }
  )

  private def post(
      sellerId: String,
      body: String
  ): ZIO[PayoutStore & BankClient, Response, Response] = {
    val response = for {
      request <- ZIO.fromEither(parseRequest(sellerId, readBody(body)))
      store   <- ZIO.service[PayoutStore]
      known   <- store.transaction(_.findPayout(request.payoutId))
      payout  <- requestPayout(request)
    } yield json(if (known.isDefined) Status.Ok else statusOf(payout), show(payout))
    response.mapError(refused)
  }

  private given JsonDecoder[RawPayoutRequest] = DeriveJsonDecoder.gen

  /** A body we cannot read is a body with every field missing. */
  private def readBody(body: String): RawPayoutRequest =
    body.fromJson[RawPayoutRequest].getOrElse(RawPayoutRequest(None, None, None))

  private def statusOf(payout: Payout): Status = payout match {
    case _: Payout.Settled | _: Payout.Rejected => Status.Created
    case _: Payout.Opened                       => Status.Accepted
  }

  private def show(payout: Payout): Json.Obj = {
    val d = payout.details
    val (status, reference) = payout match {
      case _: Payout.InReview => ("IN_REVIEW", None)
      case _: Payout.Approved => ("APPROVED", None)
      case _: Payout.Rejected => ("REJECTED", None)
      case paid: Payout.Paid  => ("PAID", Some(paid.bankReference))
      case _: Payout.Failed   => ("FAILED", None)
    }
    val fields = Seq(
      text("payoutId", d.id), text("sellerId", d.sellerId), text("status", status),
      text("amount", d.amount), text("fee", d.fee), text("net", d.net)
    )
    Json.Obj((fields ++ reference.map(text("bankReference", _)))*)
  }

  private def refused(reason: PayoutRefused): Response = reason match {
    case PayoutRefused.InvalidRequest(errors) =>
      val list = errors.map(e => Json.Obj(text("field", e.field), text("code", e.code)))
      problem(Status.BadRequest, "Invalid request", "errors" -> Json.Arr(list*))
    case PayoutRefused.SellerNotFound(id) =>
      problem(Status.NotFound, "Seller not found", text("sellerId", id))
    case PayoutRefused.PayoutIdReused(id) =>
      problem(Status.Conflict, "Payout id reused", text("payoutId", id))
    case PayoutRefused.SellerSuspended(id) =>
      problem(Status.Conflict, "Seller suspended", text("sellerId", id))
    case PayoutRefused.BelowMinimum(minimum, requested) =>
      problem(Status.UnprocessableEntity, "Below minimum",
        text("minimum", minimum), text("requested", requested))
    case PayoutRefused.InsufficientBalance(available, requested) =>
      problem(Status.Conflict, "Insufficient balance",
        text("available", available), text("requested", requested))
    case PayoutRefused.MonthlyLimitExceeded(limit, used, requested) =>
      problem(Status.Conflict, "Monthly limit exceeded",
        text("limit", limit), text("used", used), text("requested", requested))
  }

  private def problem(
      status: Status,
      title: String,
      details: (String, Json)*
  ): Response = {
    val head = Seq(
      text("type", "/problems/" + title.toLowerCase.replace(' ', '-')),
      text("title", title),
      "status" -> Json.Num(status.code)
    )
    json(status, Json.Obj((head ++ details)*), MediaType.application.`problem+json`)
  }

  private def json(
      status: Status,
      body: Json,
      mediaType: MediaType = MediaType.application.json
  ): Response =
    Response(status, Headers(Header.ContentType(mediaType)), Body.fromString(body.toJson))

  private def text(name: String, value: Any): (String, Json) =
    name -> Json.Str(value.toString)
}
