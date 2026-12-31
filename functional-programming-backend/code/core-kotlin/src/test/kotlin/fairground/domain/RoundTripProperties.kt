package fairground.domain

import arrow.core.right
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.checkAll

private val anyRequest: Arb<PayoutRequest> =
    Arb.bind(anyPayoutId, anyAmount, anyMemo) { id, amount, memo ->
        PayoutRequest(id, TOMAS.id, amount, memo)
    }

/** The three strings a client would put in its JSON. */
private fun PayoutRequest.asSent() =
    RawPayoutRequest("$payoutId", "$amount", "$memo")

class RoundTripProperties : FunSpec({
    test("money survives being printed and parsed") {
        checkAll(FIXED, anyAmount) { Money.parse(it.toString()) shouldBe it.right() }
    }
    test("a request survives being sent and parsed") {
        checkAll(FIXED, anyRequest) { request ->
            parseRequest("S-1002", request.asSent()) shouldBe request.right()
        }
    }
})
