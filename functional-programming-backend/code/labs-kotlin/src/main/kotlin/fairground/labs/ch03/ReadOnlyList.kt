package fairground.labs.ch03

import fairground.domain.Money

data class Batch(val sellerId: String, val amounts: List<Money>)

fun main() {
    val fifty = Money.ofCents(5_000)
    val source = mutableListOf(Money.ofCents(48_000))

    val batch = Batch("S-1002", source)
    source.add(fifty)
    println("source.add            ${batch.amounts}")

    (batch.amounts as MutableList<Money>).add(fifty)
    println("as MutableList, add   ${batch.amounts}")

    val copied = Batch("S-1002", java.util.List.copyOf(source))
    try {
        (copied.amounts as MutableList<Money>).add(fifty)
    } catch (e: UnsupportedOperationException) {
        println("List.copyOf, add      ${e::class.simpleName}")
    }
}
