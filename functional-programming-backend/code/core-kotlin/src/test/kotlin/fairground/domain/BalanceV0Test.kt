package fairground.domain

import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropertyTesting
import io.kotest.property.checkAll

class BalanceV0Test : FunSpec({
    PropertyTesting.shouldPrintShrinkSteps = false

    suspend fun check(sequences: Arb<List<Move>>) {
        val failure = shouldThrowAny {
            checkAll(FIXED, sequences) { moves ->
                val end = moves.fold(Ledger(TOMAS)) { ledger, move ->
                    ledger.after(move, Ledger::settleV0)
                }
                end.seller.available + end.committed() shouldBe TOMAS.available
            }
        }
        println(failure.message)
    }
    test("settleV0, shrunk by Kotest's list shrinker") { check(anyMovesPlain) }
    test("settleV0, shrunk by our own simplerMoves") { check(anyMoves) }
})
