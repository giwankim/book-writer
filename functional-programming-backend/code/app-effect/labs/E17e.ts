import { Clock, Effect, Fiber } from "effect"
import { TestClock } from "effect/testing"
import { BankUnavailable, patiently } from "../src/bank.ts"

const down = Effect.fail(new BankUnavailable({ reason: "HTTP 503" }))

/** Runs `patiently` on a clock that only moves when we say so. */
const rehearse = (attempt: Effect.Effect<string, BankUnavailable>) =>
  Effect.gen(function*() {
    const at: Array<number> = []
    const noted = Clock.currentTimeMillis.pipe(
      Effect.tap((now) => Effect.sync(() => at.push(now))),
      Effect.andThen(attempt)
    )
    const fiber = yield* Effect.forkChild(
      patiently(noted).pipe(
        Effect.catch((e) => Effect.succeed(`gave up: ${e.reason}`)),
        Effect.zip(Clock.currentTimeMillis)
      )
    )
    yield* TestClock.adjust("10 seconds")
    const [answer, end] = yield* Fiber.join(fiber)
    console.log(`  attempts at ${at.join(", ")} ms`)
    console.log(`  ${answer}, at ${end} ms`)
  }).pipe(Effect.provide(TestClock.layer()))

const started = performance.now()
console.log("== the bank says 503 every time")
await Effect.runPromise(rehearse(down))
console.log("\n== the bank never answers")
await Effect.runPromise(rehearse(Effect.never))
const real = performance.now() - started
console.log(`\nreal time for both: ${Math.round(real)} ms`)
