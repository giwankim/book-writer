import fairground.domain.Memo

fun main() {
    val memo = Memo.parse("December kiln fund").getOrNull()!!
    println(memo.copy(text = ""))
}
