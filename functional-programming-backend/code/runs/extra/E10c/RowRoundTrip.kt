import fairground.app.toPayout
import fairground.app.toRow
import fairground.domain.FIXED
import fairground.domain.anyPayout
import io.kotest.matchers.shouldBe
import io.kotest.property.checkAll

suspend fun main() {
    val seen = sortedMapOf<String, Int>()
    checkAll(FIXED, anyPayout) { payout ->
        payout.toRow().toPayout() shouldBe payout
        seen.merge(payout.toRow().status, 1, Int::plus)
    }
    println("1,000 payouts came back from their rows unchanged")
    println(seen)
}
