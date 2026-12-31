package fairground.app

import arrow.core.Either
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/** One blocking transaction. Call it from Dispatchers.IO. */
@Component
class Tx(private val template: TransactionTemplate) {

    /** Commits a Right. Rolls back a Left, and any exception. */
    fun <E, A> either(block: () -> Either<E, A>): Either<E, A> =
        template.execute { status ->
            block().onLeft { status.setRollbackOnly() }
        }

    /** For work that cannot refuse. Rolls back on an exception. */
    fun <A> execute(block: () -> A): A = template.execute { block() }
}
