package fairground.domain

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import io.kotest.property.checkAll
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

/** The rule as the contract words it, slow and obvious. */
fun feeByTheBook(amount: Money): Money {
    val onePercent = BigDecimal(amount.toString()) * BigDecimal("0.01")
    val fee = onePercent.setScale(2, HALF_UP)
        .max(BigDecimal("0.50"))
        .min(BigDecimal("20.00"))
    return usd(fee.toPlainString())
}

class FeeProperties : FunSpec({
    test("the amount that caught feeForV0") {
        feeFor(usd("58.50")) shouldBe usd("0.59")
    }
    test("the fee is never under 0.50 or over 20.00") {
        checkAll(FIXED, anyAmount) { amount ->
            feeFor(amount) shouldBeGreaterThanOrEqualTo usd("0.50")
            feeFor(amount) shouldBeLessThanOrEqualTo usd("20.00")
        }
    }
    test("a bigger payout never has a smaller fee") {
        checkAll(FIXED, anyAmount, anyAmount) { a, b ->
            feeFor(minOf(a, b)) shouldBeLessThanOrEqualTo feeFor(maxOf(a, b))
        }
    }
    test("fee and net add up to the amount") {
        checkAll(FIXED, anyDetails) { it.net + it.fee shouldBe it.amount }
    }
    test("the fee is the one in the contract") {
        checkAll(FIXED, anyAmount) { feeFor(it) shouldBe feeByTheBook(it) }
    }
})
