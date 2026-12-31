package fairground.domain

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropertyTesting
import io.kotest.property.checkAll

class FeeV0Test : FunSpec({
    PropertyTesting.shouldPrintShrinkSteps = false

    suspend fun check(iterations: Int, amounts: Arb<Money>) {
        checkAll(FIXED.copy(iterations = iterations), amounts) { amount ->
            feeForV0(amount) shouldBe feeByTheBook(amount)
        }
    }
    test("feeForV0 passes the sample table") {
        val table = listOf("5.00" to "0.50", "480.00" to "4.80", "2500.00" to "20.00")
        for ((amount, fee) in table) {
            feeForV0(usd(amount)) shouldBe usd(fee)
        }
    }
    test("feeForV0, 1,000 random amounts") {
        check(1_000, anyAmount)
        println("found nothing")
    }
    test("feeForV0, 10,000 random amounts") {
        println(shouldThrowAny { check(10_000, anyAmount) }.message)
    }
    test("feeForV0, 10,000 random amounts, shrunk by dollars") {
        println(shouldThrowAny { check(10_000, anyAmountShrunkByDollars) }.message)
    }
    test("feeForV0, every amount up to 5,000.00") {
        val wrong = (1L..500_000L).map(Money::ofCents)
            .filter { feeForV0(it) != feeByTheBook(it) }
        println("${wrong.size} of 500,000 are wrong; the smallest: ${wrong.take(5)}")
        for (amount in wrong.take(1)) {
            val (got, wanted) = feeForV0(amount) to feeByTheBook(amount)
            println("$amount: feeForV0 $got, contract $wanted")
        }
    }
})
