package fairground.labs.ch04

tailrec fun sum(cents: List<Long>, from: Int = 0, soFar: Long = 0): Long =
    if (from == cents.size) soFar
    else sum(cents, from + 1, soFar + cents[from])

fun main() {
    println("tailrec sum        1,000,000 amounts  ${sum(List(1_000_000) { 100L })}")
}
