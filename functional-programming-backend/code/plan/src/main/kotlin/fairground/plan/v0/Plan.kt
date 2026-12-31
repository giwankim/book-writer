package fairground.plan.v0

import arrow.core.*

/** Work that has been described and not done. Only run does it. */
class Plan<out E, out A>(private val work: () -> Either<E, A>) {
    fun run(): Either<E, A> = work()

    companion object {
        fun <A> succeed(value: A): Plan<Nothing, A> =
            Plan { value.right() }
        fun <E> fail(error: E): Plan<E, Nothing> =
            Plan { error.left() }
        fun <A> sync(action: () -> A): Plan<Nothing, A> =
            Plan { action().right() }
    }
}

fun <E, A, B> Plan<E, A>.map(f: (A) -> B): Plan<E, B> =
    flatMap { Plan.succeed(f(it)) }

fun <E, A, B> Plan<E, A>.flatMap(f: (A) -> Plan<E, B>): Plan<E, B> =
    Plan { run().flatMap { f(it).run() } }
