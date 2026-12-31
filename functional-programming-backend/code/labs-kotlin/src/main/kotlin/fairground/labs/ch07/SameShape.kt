package fairground.labs.ch07

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.left
import arrow.core.right

private fun half(n: Int): Either<String, Int> =
    if (n % 2 == 0) (n / 2).right() else "$n is odd".left()

private fun minusOne(n: Int): Either<String, Int> =
    if (n > 0) (n - 1).right() else "$n is not positive".left()

private fun halfOrNull(n: Int): Int? = if (n % 2 == 0) n / 2 else null
private fun minusOneOrNull(n: Int): Int? = if (n > 0) n - 1 else null

fun main() {
    println("--- Kotlin: null, List, Either")
    println("null    ${48.let(::halfOrNull)?.let(::minusOneOrNull)}")
    val list = listOf(48).flatMap { listOf(it, it / 2) }.flatMap { listOf(it, it - 1) }
    println("List    $list")
    println("Either  ${half(48).flatMap(::minusOne)}")

    println()
    println("--- does the grouping matter?")
    for (n in listOf(50, 48, 7, 0)) {
        val left = half(n).flatMap(::minusOne).flatMap(::half)
        val right = half(n).flatMap { a -> minusOne(a).flatMap(::half) }
        println("$n: $left / $right -> ${if (left == right) "same" else "DIFFERENT"}")
    }
}
