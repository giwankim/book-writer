package fairground.plan.shop

import arrow.core.Either
import fairground.domain.*

/** The same scenes for both versions of Plan. */
fun playScenarios(requestPayout: (PayoutRequest, Shop) -> Either<PayoutRefused, Payout>) {
    fun play(
        title: String, bank: ScriptedBank,
        amount: String = "480.00", idEnd: String = "0480",
    ) {
        println()
        println("--- $title")
        val shop = sampleShop(bank)
        val request = sampleRequest("S-1002", amount, idEnd)
        try {
            println("  = ${describe(requestPayout(request, shop))}")
        } catch (defect: IllegalStateException) {
            println("  threw: ${defect.message}")
        }
        val seller = shop.store.findSeller(request.sellerId)!!
        println("  balance ${seller.available}, open sessions ${bank.openSessions}")
    }

    println("--- every sample seller asks for 480.00")
    for (id in listOf("S-1001", "S-1002", "S-1003", "S-1004", "S-9999")) {
        val shop = sampleShop(ScriptedBank(aloud = false))
        println("$id  ${describe(requestPayout(sampleRequest(id, "480.00"), shop))}")
    }
    play("2500.00 waits for review, so no bank", ScriptedBank(), "2500.00", "2500")
    play("retry: down twice, then ok", ScriptedBank("down", "down", "ok"))
    play("retry gives up: down four times", ScriptedBank("down", "down", "down", "down"))
    play("a decline is an answer: no retry", ScriptedBank("decline"))
    play("bracket: the transfer throws", ScriptedBank("gibberish"))

    println()
    println("--- the same request twice")
    val shop = sampleShop(ScriptedBank())
    repeat(2) {
        println("  = ${describe(requestPayout(sampleRequest("S-1002", "480.00"), shop))}")
    }
}

private fun describe(result: Either<PayoutRefused, Payout>): String =
    result.fold({ it.toString() }) { payout ->
        val state = when (payout) {
            is Payout.InReview -> "InReview"
            is Payout.Approved -> "Approved"
            is Payout.Rejected -> "Rejected"
            is Payout.Paid -> "Paid ${payout.bankReference}"
            is Payout.Failed -> "Failed ${payout.code}"
        }
        "$state, fee ${payout.details.fee}, net ${payout.details.net}"
    }
