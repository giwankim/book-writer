package fairground.plan.v1

/** ((0 + 1) + 1) + 1 ... : each step is added to the end of a finished plan. */
fun addedToTheEnd(steps: Int): Plan<Any?, Nothing, Int> =
    (1..steps).fold(Plan.succeed(0)) { plan, _ -> plan.flatMap { Plan.succeed(it + 1) } }

/** A step that says what comes next, as a loop written with flatMap does. */
fun countUp(from: Int, to: Int): Plan<Any?, Nothing, Int> =
    if (from == to) Plan.succeed(to)
    else Plan.succeed(from + 1).flatMap { countUp(it, to) }

fun main() {
    for (steps in listOf(100, 1_000, 100_000)) {
        println("%,d steps".format(steps))
        println("  added to the end:    ${outcome { addedToTheEnd(steps).run(Unit) }}")
        println("  each names the next: ${outcome { countUp(0, steps).run(Unit) }}")
    }
}

private fun outcome(run: () -> Any): String =
    try { run().toString() } catch (_: StackOverflowError) { "StackOverflowError" }
