package fairground.app.runs

import fairground.app.NOW
import fairground.app.TOMAS
import fairground.app.request
import fairground.app.usd
import fairground.domain.BankOutcome
import fairground.domain.Payout
import fairground.domain.PayoutId
import fairground.domain.approve
import fairground.domain.decide
import fairground.domain.reject
import fairground.domain.settle
import java.util.UUID

fun main() = with(Database) {
    reset()
    fun opened(amount: String, id: String): Payout.Opened =
        decide(request(TOMAS, amount, id), TOMAS, usd("0"), NOW).getOrNull()!!

    title("Each state, written and read back")
    val inReview = opened("2500.00", "1001") as Payout.InReview
    val toReject = opened("2500.00", "1002") as Payout.InReview
    val approved = opened("480.00", "1003") as Payout.Approved
    val toPay = opened("480.00", "1004") as Payout.Approved
    val toFail = opened("480.00", "1005") as Payout.Approved
    listOf(inReview, toReject, approved, toPay, toFail).forEach(store::insert)

    val rejected = reject(toReject, "no invoice", NOW)
    val paid = settle(toPay, BankOutcome.Accepted("BNK-000001"), NOW)
    val failed = settle(toFail, BankOutcome.Declined("ACCOUNT_CLOSED"), NOW)
    for (payout in listOf(rejected, paid, failed)) store.update(payout)

    for (payout in listOf(inReview, approved, rejected, paid, failed)) {
        val read = store.findPayout(payout.details.id)
        println("%-9s same value: %s".format(read!!::class.simpleName, read == payout))
    }
    val used = store.usedSince(TOMAS.id, NOW, NOW.plusSeconds(1))
    println("used: $used")
    println("(2500.00 + 480.00 + 480.00; Rejected and Failed do not count)")

    title("A status this version of the code has never heard of")
    val id = UUID.fromString("00000000-0000-4000-8000-000000001003")
    jdbc.sql("alter table payouts drop constraint payouts_status_check").update()
    jdbc.sql("update payouts set status = 'RETURNED' where id = ?").param(id).update()
    try {
        println(store.findPayout(PayoutId(id)))
    } catch (e: IllegalStateException) {
        println(e)
    }
    close()
}
