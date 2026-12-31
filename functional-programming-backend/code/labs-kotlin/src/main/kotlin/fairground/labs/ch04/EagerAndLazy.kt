package fairground.labs.ch04

import fairground.domain.Money
import fairground.domain.feeFor

private fun large(amount: Money): Boolean {
    println("  large? $amount")
    return amount >= Money.ofCents(40_000)
}

private fun fee(amount: Money): Money {
    println("  fee of $amount")
    return feeFor(amount)
}

fun main() {
    val amounts = listOf(
        Money.ofCents(10_000), Money.ofCents(48_000), Money.ofCents(250_000),
    )

    println("List: filter, map, first()")
    println("  " + amounts.filter(::large).map(::fee).first())

    println("Sequence: filter, map")
    val fees = amounts.asSequence().filter(::large).map(::fee)
    println("  (nothing yet)")

    println("first()")
    println("  " + fees.first())

    println("toList() on the same sequence")
    println("  " + fees.toList())
}
