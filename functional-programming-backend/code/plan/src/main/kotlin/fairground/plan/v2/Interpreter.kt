package fairground.plan.v2

import arrow.core.Either

// Neighbouring steps have different types, so the loop has none.
private typealias AnyPlan = Plan<Any?, Any?, Any?>
private typealias AnyResult = Either<Any?, Any?>
private typealias AnyPending = Pending<Any?, Any?, Any?>

/** Runs a plan with a loop. What is still to do waits in a list, not on the stack. */
@Suppress("UNCHECKED_CAST")
internal fun <R, E, A> interpret(
    plan: Plan<R, E, A>,
    env: R,
): Either<E, A> {
    val waiting = ArrayDeque<AnyPending>()
    var current = plan as AnyPlan
    try {
        while (true) {
            when (val step = current) {
                is Work -> {
                    val result = step.work(env)
                    current = resume(result, waiting, env)
                        ?: return result as Either<E, A>
                }
                is Pending -> {
                    waiting.addLast(step)
                    current = step.first as AnyPlan
                }
            }
        }
    } catch (defect: Throwable) {
        abandon(waiting, env, defect)
        throw defect
    }
}

/** Finds the step that was waiting for this result, or null if none was. */
@Suppress("UNCHECKED_CAST")
private fun resume(
    result: AnyResult,
    waiting: ArrayDeque<AnyPending>,
    env: Any?,
): AnyPlan? {
    while (true) {
        when (val step = waiting.removeLastOrNull() ?: return null) {
            is FlatMap<*, *, *, *> -> if (result is Either.Right)
                return (step.next as (Any?) -> AnyPlan)(result.value)
            is CatchAll<*, *, *, *> -> if (result is Either.Left)
                return (step.handle as (Any?) -> AnyPlan)(result.value)
            is Finally<*, *, *> -> (step.finalizer as AnyPlan).run(env)
        }
    }
}

/** A step threw. Nothing else runs, except the finalizers. */
private fun abandon(
    waiting: ArrayDeque<AnyPending>,
    env: Any?,
    defect: Throwable,
) {
    while (true) {
        val step = waiting.removeLastOrNull() ?: return
        if (step is Finally<*, *, *>) {
            try {
                @Suppress("UNCHECKED_CAST")
                (step.finalizer as AnyPlan).run(env)
            } catch (another: Throwable) {
                defect.addSuppressed(another)
            }
        }
    }
}
