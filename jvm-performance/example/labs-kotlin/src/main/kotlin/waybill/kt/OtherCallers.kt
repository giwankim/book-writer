package waybill.kt

/** Other code in the same process that uses the same functions. */
class OtherCallers(private val minutes: IntArray) {
    private val list = minutes.toList()

    fun run(): Int =
        countIf(minutes) { it > 1_000 } +
            countIf(minutes) { it % 2 == 0 } +
            countIf(minutes) { it < 300 } +
            list.asSequence().filter { it > 1_000 }.map { it / 60 }.sum() +
            list.asSequence().filter { it < 300 }.map { it * 2 }.sum() +
            list.asSequence().filter { it % 2 == 0 }.map { it - 1 }.sum()
}
