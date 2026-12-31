package fairground.domain

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import java.math.BigDecimal
import java.util.UUID

data class FieldError(val field: String, val code: String)

@JvmInline value class SellerId(val value: String) {
    override fun toString() = value
}

@JvmInline value class PayoutId(val value: UUID) {
    override fun toString() = value.toString()

    companion object {
        fun parse(raw: String): Either<FieldError, PayoutId> {
            val id = try { UUID.fromString(raw) } catch (_: IllegalArgumentException) { null }
            return if (id != null && id.toString().equals(raw, ignoreCase = true)) PayoutId(id).right()
            else FieldError("payoutId", "not-a-uuid").left()
        }
    }
}

/** US dollars, counted in cents. Never negative. */
@JvmInline value class Money private constructor(val cents: Long) : Comparable<Money> {
    operator fun plus(other: Money): Money = ofCents(Math.addExact(cents, other.cents))
    operator fun minus(other: Money): Money = ofCents(cents - other.cents)
    override fun compareTo(other: Money): Int = cents.compareTo(other.cents)
    override fun toString(): String = BigDecimal.valueOf(cents, 2).toPlainString()

    companion object {
        private val DECIMAL = Regex("""\d{1,13}(\.\d{1,2})?""")

        fun ofCents(cents: Long): Money {
            require(cents >= 0) { "negative money: $cents" }
            return Money(cents)
        }

        fun parse(raw: String): Either<FieldError, Money> =
            if (DECIMAL.matches(raw)) ofCents(BigDecimal(raw).movePointRight(2).longValueExact()).right()
            else FieldError("amount", "not-a-decimal").left()
    }
}

/** One to 35 characters of text that will appear on the bank statement. */
class Memo private constructor(val text: String) {
    override fun equals(other: Any?) = other is Memo && other.text == text
    override fun hashCode() = text.hashCode()
    override fun toString() = text

    companion object {
        const val MAX_LENGTH = 35

        fun parse(raw: String): Either<FieldError, Memo> = when {
            raw.isBlank() -> FieldError("memo", "blank").left()
            raw.length > MAX_LENGTH -> FieldError("memo", "too-long").left()
            else -> Memo(raw).right()
        }
    }
}
