package waybill.kt

fun countIf(minutes: IntArray, test: (Int) -> Boolean): Int {
    var count = 0
    for (m in minutes) if (test(m)) count++
    return count
}

inline fun countIfInline(
    minutes: IntArray, test: (Int) -> Boolean,
): Int {
    var count = 0
    for (m in minutes) if (test(m)) count++
    return count
}

fun longest(vararg minutes: Int): Int {
    var longest = 0
    for (m in minutes) if (m > longest) longest = m
    return longest
}

fun firstOver(minutes: IntArray, limit: Int): Int? {
    for (m in minutes) if (m > limit) return m
    return null
}

class Conveniences(private val minutes: IntArray) {
    var isLate: (Int) -> Boolean = { false }

    fun inlined(limit: Int) = countIfInline(minutes) { it > limit }

    fun capturing(limit: Int) = countIf(minutes) { it > limit }

    fun nonCapturing() = countIf(minutes) { it > 480 }

    fun keepCapturing(limit: Int) {
        isLate = { it > limit }
    }

    fun keepNonCapturing() {
        isLate = { it > 480 }
    }

    fun spread() = longest(*minutes)

    fun passArray() = longest(minutes = minutes)

    fun nullableInt(limit: Int): Int = firstOver(minutes, limit) ?: 0
}
