package fairground.zio.domain

import java.util.UUID
import scala.util.Try

final case class FieldError(field: String, code: String)

final case class SellerId(value: String) {
  override def toString: String = value
}

final case class PayoutId(value: UUID) {
  override def toString: String = value.toString
}

object PayoutId {
  def parse(raw: String): Either[FieldError, PayoutId] =
    Try(UUID.fromString(raw)).toOption
      .filter(_.toString.equalsIgnoreCase(raw))
      .map(PayoutId(_))
      .toRight(FieldError("payoutId", "not-a-uuid"))
}

/** US dollars, counted in cents. Never negative. */
final case class Money private (cents: Long) extends Ordered[Money] {
  def +(other: Money): Money = Money.ofCents(Math.addExact(cents, other.cents))
  def -(other: Money): Money = Money.ofCents(cents - other.cents)
  def compare(other: Money): Int = cents.compare(other.cents)
  override def toString: String = BigDecimal(cents, 2).bigDecimal.toPlainString
}

object Money {
  def ofCents(cents: Long): Money = {
    if (cents < 0) throw IllegalArgumentException(s"negative money: $cents")
    Money(cents)
  }

  def parse(raw: String): Either[FieldError, Money] =
    if (raw.matches("""\d{1,13}(\.\d{1,2})?"""))
      Right(ofCents((BigDecimal(raw) * 100).toLongExact))
    else Left(FieldError("amount", "not-a-decimal"))
}

/** One to 35 characters of text that will appear on the bank statement. */
final case class Memo private (text: String) {
  override def toString: String = text
}

object Memo {
  val MaxLength = 35

  def parse(raw: String): Either[FieldError, Memo] =
    if (raw.isBlank) Left(FieldError("memo", "blank"))
    else if (raw.length > MaxLength) Left(FieldError("memo", "too-long"))
    else Right(Memo(raw))
}
