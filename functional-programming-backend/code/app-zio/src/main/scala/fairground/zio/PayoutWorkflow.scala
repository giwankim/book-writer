package fairground.zio

import fairground.zio.domain.*
import fairground.zio.domain.PayoutRefused.{PayoutIdReused, SellerNotFound}
import java.time.{Instant, YearMonth, ZoneOffset}
import zio.*

/** What is left to do once the first transaction has committed. */
private enum NextStep {
  case CallBank(payout: Payout.Approved)
  case Reply(payout: Payout)
}
import NextStep.*

def requestPayout(request: PayoutRequest)
    : ZIO[PayoutStore & BankClient, PayoutRefused, Payout] =
  for {
    now    <- Clock.instant
    store  <- ZIO.service[PayoutStore]
    step   <- store.transaction(tx => open(tx, request, now))
    payout <- finish(step)
  } yield payout

private def finish(
    step: NextStep
): URIO[PayoutStore & BankClient, Payout] =
  step match {
    case CallBank(approved) => sendAndSettle(approved)
    case Reply(payout)      => ZIO.succeed(payout)
  }

private def open(
    tx: PayoutTx,
    request: PayoutRequest,
    now: Instant
): IO[PayoutRefused, NextStep] =
  for {
    seller <- tx.lockSeller(request.sellerId)
                .someOrFail(SellerNotFound(request.sellerId))
    known  <- tx.findPayout(request.payoutId)
    step   <- known match {
                case None => openNew(tx, request, seller, now)
                case Some(payout) if matches(payout, request) =>
                  ZIO.succeed(Reply(payout))
                case Some(_) =>
                  ZIO.fail(PayoutIdReused(request.payoutId))
              }
  } yield step

private def openNew(
    tx: PayoutTx,
    request: PayoutRequest,
    seller: Seller,
    now: Instant
): IO[PayoutRefused, NextStep] = {
  val month = YearMonth.from(now.atOffset(ZoneOffset.UTC))
  val next = month.plusMonths(1)
  for {
    used   <- tx.usedSince(seller.id, startOf(month), startOf(next))
    opened <- ZIO.fromEither(decide(request, seller, used, now))
    _      <- tx.insert(opened)
    _      <- tx.save(seller.reserve(opened.details.amount))
  } yield opened match {
    case approved: Payout.Approved => CallBank(approved)
    case inReview: Payout.InReview => Reply(inReview)
  }
}

private def startOf(month: YearMonth): Instant =
  month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant

private def matches(payout: Payout, request: PayoutRequest): Boolean = {
  val known = payout.details
  known.sellerId == request.sellerId &&
  known.amount == request.amount &&
  known.memo == request.memo
}

/** No answer is not a failure: the money may have moved. */
private def sendAndSettle(
    approved: Payout.Approved
): URIO[PayoutStore & BankClient, Payout] = {
  val settled = for {
    bank    <- ZIO.service[BankClient]
    store   <- ZIO.service[PayoutStore]
    outcome <- bank.send(approved)
    now     <- Clock.instant
    payout  <- store.transaction(tx => record(tx, approved, outcome, now))
  } yield payout

  settled.catchAll { case BankUnavailable(reason) =>
    ZIO.logWarning(s"${approved.details.id} stays approved: $reason")
      .as(approved)
  }
}

/** Someone else may have closed it meanwhile, so read it again. */
private def record(
    tx: PayoutTx,
    sent: Payout.Approved,
    outcome: BankOutcome,
    now: Instant
): UIO[Payout] =
  for {
    seller  <- tx.lockSeller(sent.details.sellerId)
                 .someOrElseZIO(gone(sent))
    current <- tx.findPayout(sent.details.id)
                 .someOrElseZIO(gone(sent))
    payout  <- current match {
                 case approved: Payout.Approved =>
                   val settled = settle(approved, outcome, now)
                   tx.update(settled) *>
                     giveBack(tx, seller, settled).as(settled)
                 case closed => ZIO.succeed(closed)
               }
  } yield payout

private def giveBack(
    tx: PayoutTx,
    seller: Seller,
    settled: Payout.Settled
): UIO[Unit] =
  settled match {
    case _: Payout.Paid   => ZIO.unit
    case _: Payout.Failed =>
      tx.save(seller.release(settled.details.amount))
  }

private def gone(payout: Payout): UIO[Nothing] =
  ZIO.dieMessage(s"payout ${payout.details.id} or its seller is gone")

/** Sends stuck payouts again, three at a time. Counts the closed. */
val resendStuck: URIO[PayoutStore & BankClient, Int] =
  for {
    now     <- Clock.instant
    store   <- ZIO.service[PayoutStore]
    stuck   <- store.transaction(_.stuckApproved(now.minusSeconds(60)))
    results <- ZIO.foreachPar(stuck)(sendAndSettle).withParallelism(3)
  } yield results.count {
    case _: Payout.Settled => true
    case _                 => false
  }
