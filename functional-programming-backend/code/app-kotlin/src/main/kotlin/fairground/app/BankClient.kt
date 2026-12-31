package fairground.app

import arrow.core.Either
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Payout

/** Left means that nobody knows whether the money moved. */
fun interface BankClient {
    suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome>
}
