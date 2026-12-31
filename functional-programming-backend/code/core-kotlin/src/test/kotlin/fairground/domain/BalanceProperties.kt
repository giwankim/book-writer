package fairground.domain

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.checkAll

class BalanceProperties : FunSpec({
    test("no sequence of moves makes or loses money") {
        var changes = 0
        checkAll(FIXED, anyMoves) { moves ->
            val end = moves.fold(Ledger(TOMAS)) { ledger, move ->
                ledger.after(move).also { if (it != ledger) changes++ }
            }
            end.seller.available + end.committed() shouldBe TOMAS.available
        }
        println("1,000 sequences, $changes moves that changed something")
    }
})
