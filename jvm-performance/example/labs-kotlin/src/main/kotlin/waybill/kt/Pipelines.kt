@file:JvmName("Pipelines")

package waybill.kt

fun listSum(minutes: List<Int>): Int =
    minutes.filter { it > 0 }.map { it + 45 }.sum()

fun sequenceSum(minutes: List<Int>): Int =
    minutes.asSequence().filter { it > 0 }.map { it + 45 }.sum()

fun loopSum(minutes: List<Int>): Int {
    var sum = 0
    for (m in minutes) if (m > 0) sum += m + 45
    return sum
}

fun listSorted(minutes: List<Int>): List<Int> =
    minutes.filter { it > 0 }.map { it + 45 }.sorted()

fun sequenceSorted(minutes: List<Int>): List<Int> =
    minutes.asSequence().filter { it > 0 }.map { it + 45 }
        .sorted().toList()

fun loopSorted(minutes: List<Int>): IntArray {
    val usable = IntArray(minutes.size)
    var size = 0
    for (m in minutes) if (m > 0) usable[size++] = m + 45
    usable.sort(0, size)
    return usable.copyOf(size)
}

fun listSum(minutes: IntArray): Int =
    minutes.filter { it > 0 }.map { it + 45 }.sum()

fun sequenceSum(minutes: IntArray): Int =
    minutes.asSequence().filter { it > 0 }.map { it + 45 }.sum()

fun sumOf(minutes: IntArray): Int =
    minutes.sumOf { if (it > 0) it + 45 else 0 }
