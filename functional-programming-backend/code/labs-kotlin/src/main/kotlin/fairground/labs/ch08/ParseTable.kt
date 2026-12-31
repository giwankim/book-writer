package fairground.labs.ch08

import fairground.domain.Memo
import fairground.domain.Money

fun main() {
    println("Money.parse")
    val amounts = listOf(
        "480.00", "480", "480.5", "0480.00", "0", "480.005", "4.8.0", "-1.00",
        "1e3", "1,000.00", "$480", " 480.00", "",
    )
    for (raw in amounts) {
        val answer = Money.parse(raw).fold({ it.code }, { "${it.cents} cents" })
        println("  ${"\"$raw\"".padEnd(12)} $answer")
    }

    println("Memo.parse")
    for ((label, raw) in listOf(
        "18 characters" to "December kiln fund",
        "35 characters" to "x".repeat(35),
        "36 characters" to "x".repeat(36),
        "one space" to " ",
        "empty" to "",
    )) {
        println("  ${label.padEnd(14)} ${Memo.parse(raw).fold({ it.code }, { "ok" })}")
    }
}
