package fairground.plan.v1

import arrow.core.*

/** Work that has been described and not done. Only run does it. */
class Plan<in R, out E, out A>(private val work: (R) -> Either<E, A>) {
    fun run(env: R): Either<E, A> = work(env)

    companion object {
        fun <A> succeed(value: A): Plan<Any?, Nothing, A> =
            Plan { value.right() }
        fun <E> fail(error: E): Plan<Any?, E, Nothing> =
            Plan { error.left() }
        fun <A> sync(action: () -> A): Plan<Any?, Nothing, A> =
            Plan { action().right() }
    }
}

fun <R, E, A, B> Plan<R, E, A>.map(f: (A) -> B): Plan<R, E, B> =
    flatMap { Plan.succeed(f(it)) }

fun <R, E, A, B> Plan<R, E, A>.flatMap(
    f: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = Plan { env -> run(env).flatMap { f(it).run(env) } }

fun <R, E, F, A> Plan<R, E, A>.catchAll(
    f: (E) -> Plan<R, F, A>,
): Plan<R, F, A> =
    Plan { env -> run(env).fold({ f(it).run(env) }, { it.right() }) }

fun <R, E, A> Plan<R, E, A>.retry(times: Int): Plan<R, E, A> =
    if (times == 0) this else catchAll { retry(times - 1) }

fun <R, E, A, B> bracket(
    acquire: Plan<R, E, A>,
    release: (A) -> Plan<R, Nothing, Unit>,
    use: (A) -> Plan<R, E, B>,
): Plan<R, E, B> = Plan { env ->
    acquire.run(env).flatMap { resource ->
        try { use(resource).run(env) }
        finally { release(resource).run(env) }
    }
}
