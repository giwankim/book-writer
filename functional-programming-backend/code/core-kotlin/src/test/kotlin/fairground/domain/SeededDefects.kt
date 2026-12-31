package fairground.domain

import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

// Wrong on purpose, to see what the properties make of them.

fun feeForV0(amount: Money): Money {
    val dollars = amount.cents / 100.0
    val fee = BigDecimal(dollars * 0.01).setScale(2, HALF_UP)
        .max(BigDecimal("0.50"))
        .min(BigDecimal("20.00"))
    return usd(fee.toPlainString())
}

/** Takes any payout, and never asks whether it has been settled before. */
fun Ledger.settleV0(
    payout: Payout, outcome: BankOutcome,
): Ledger = when (outcome) {
    is BankOutcome.Accepted ->
        replace(payout, Payout.Paid(payout.details, NOW, outcome.reference, NOW))
    is BankOutcome.Declined ->
        replace(payout, Payout.Failed(payout.details, NOW, outcome.code, NOW))
            .release(payout)
}
