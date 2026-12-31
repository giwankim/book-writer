package fairground.zio

import fairground.zio.domain.{BankOutcome, BankUnavailable}
import zio.*
import zio.test.*

object PatienceSpec extends ZIOSpecDefault {

  /** Runs the policy around a bank and notes when each attempt starts, in ms. */
  private def attempts[A](answer: IO[BankUnavailable, A]) =
    for {
      starts <- Ref.make(Chunk.empty[Long])
      note    = Clock.instant.flatMap(t => starts.update(_ :+ t.toEpochMilli))
      fiber  <- BankClient.patiently(note *> answer).either.fork
      _      <- TestClock.adjust(10.seconds)
      result <- fiber.join
      times  <- starts.get
    } yield (result, times)

  def spec = suite("patience")(
    test("a bank that is down gets four attempts, 100, 200 and 400 ms apart") {
      for {
        (result, times) <- attempts(ZIO.fail(BankUnavailable("HTTP 503")))
      } yield assertTrue(
        result == Left(BankUnavailable("HTTP 503")),
        times == Chunk(0L, 100L, 300L, 700L)
      )
    },
    test("a silent bank gets two seconds per attempt") {
      for {
        (result, times) <- attempts(ZIO.never)
      } yield assertTrue(
        result == Left(BankUnavailable("no answer in 2 s")),
        times == Chunk(0L, 2100L, 4300L, 6700L)
      )
    },
    test("a refusal by the bank is an answer, so there is one attempt") {
      val declined = BankOutcome.Declined("ACCOUNT_CLOSED")
      for {
        (result, times) <- attempts(ZIO.succeed(declined))
      } yield assertTrue(result == Right(declined), times == Chunk(0L))
    }
  )
}
