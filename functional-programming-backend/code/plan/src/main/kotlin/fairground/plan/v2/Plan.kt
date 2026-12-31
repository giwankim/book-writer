package fairground.plan.v2

import arrow.core.Either
import arrow.core.left
import arrow.core.right

/** The same type, with each step written down as data. */
sealed interface Plan<in R, out E, out A> {
    fun run(env: R): Either<E, A> = interpret(this, env)

    companion object {
        operator fun <R, E, A> invoke(
            work: (R) -> Either<E, A>,
        ): Plan<R, E, A> = Work(work)
        fun <A> succeed(value: A): Plan<Any?, Nothing, A> =
            Plan { value.right() }
        fun <E> fail(error: E): Plan<Any?, E, Nothing> =
            Plan { error.left() }
        fun <A> sync(action: () -> A): Plan<Any?, Nothing, A> =
            Plan { action().right() }
    }
}

internal class Work<in R, out E, out A>(
    val work: (R) -> Either<E, A>,
) : Plan<R, E, A>

/** A step that needs another one to finish first. */
internal sealed interface Pending<in R, out E, out A> : Plan<R, E, A> {
    val first: Plan<*, *, *>
}

internal class FlatMap<R, E, A, B>(
    override val first: Plan<R, E, A>,
    val next: (A) -> Plan<R, E, B>,
) : Pending<R, E, B>

internal class CatchAll<R, E, F, A>(
    override val first: Plan<R, E, A>,
    val handle: (E) -> Plan<R, F, A>,
) : Pending<R, F, A>

internal class Finally<R, E, A>(
    override val first: Plan<R, E, A>,
    val finalizer: Plan<R, Nothing, Unit>,
) : Pending<R, E, A>

fun <R, E, A, B> Plan<R, E, A>.map(f: (A) -> B): Plan<R, E, B> =
    flatMap { Plan.succeed(f(it)) }

fun <R, E, A, B> Plan<R, E, A>.flatMap(
    f: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = FlatMap(this, f)

fun <R, E, F, A> Plan<R, E, A>.catchAll(
    f: (E) -> Plan<R, F, A>,
): Plan<R, F, A> = CatchAll(this, f)

fun <R, E, A> Plan<R, E, A>.retry(times: Int): Plan<R, E, A> =
    if (times == 0) this else catchAll { retry(times - 1) }

fun <R, E, A, B> bracket(
    acquire: Plan<R, E, A>,
    release: (A) -> Plan<R, Nothing, Unit>,
    use: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = acquire.flatMap { resource ->
    val held = Plan.succeed(resource)
    Finally(held.flatMap(use), held.flatMap(release))
}
