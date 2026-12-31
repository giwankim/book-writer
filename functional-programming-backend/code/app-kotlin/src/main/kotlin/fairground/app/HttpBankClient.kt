package fairground.app

import arrow.core.Either
import arrow.core.left
import arrow.core.raise.either
import arrow.fx.coroutines.resourceScope
import arrow.resilience.Schedule
import arrow.resilience.retryEither
import fairground.domain.BankOutcome
import fairground.domain.BankUnavailable
import fairground.domain.Payout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import org.springframework.stereotype.Component

/** One session, up to four attempts, ten seconds to get an answer. */
@Component
class HttpBankClient(private val api: BankApi) : BankClient {

    private val retries =
        Schedule.exponential<BankUnavailable>(100.milliseconds) and
            Schedule.recurs(3)

    override suspend fun send(
        payout: Payout.Approved,
    ): Either<BankUnavailable, BankOutcome> = resourceScope {
        within(10.seconds) {
            either {
                val session = install({
                    within(2.seconds) { api.openSession() }.bind()
                }) { id, _ ->
                    within(2.seconds) { api.closeSession(id) }
                }
                retries.retryEither {
                    within(2.seconds) { api.transfer(session, payout) }
                }.bind()
            }
        }
    }
}

/** No answer in time is an ordinary Left, not an exception. */
internal suspend fun <A> within(
    limit: Duration,
    call: suspend () -> Either<BankUnavailable, A>,
): Either<BankUnavailable, A> =
    withTimeoutOrNull(limit) { call() }
        ?: BankUnavailable("no answer within $limit").left()
