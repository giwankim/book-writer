@ConsistentCopyVisibility
data class Memo private constructor(val text: String) {
    companion object {
        fun parse(raw: String): Memo? =
            if (raw.isNotBlank() && raw.length <= 35) Memo(raw) else null
    }
}

fun main() {
    val memo = Memo.parse("December kiln fund")!!
    println(memo.copy(text = ""))
}
