import { Effect } from "effect"
import { ofCents, type PayoutRefused, type SellerId } from "../src/domain.ts"

const pause = () => new Promise((wake) => setTimeout(wake, 20))

console.log("== a Promise is already running")
const promise = (async () => { console.log("  sending"); return "BNK-1" })()
console.log("  made the promise")
await pause()
console.log("  awaited twice:", await promise, await promise)

console.log("\n== an Effect is a description")
const effect = Effect.sync(() => { console.log("  sending"); return "BNK-1" })
console.log("  made the effect")
await pause()
console.log("  now run it twice")
await Effect.runPromise(effect)
await Effect.runPromise(effect)

console.log("\n== the type remembers what is left")
type Two = Extract<PayoutRefused,
  { _tag: "SellerSuspended" | "BelowMinimum" }>

const check = (cents: number): Effect.Effect<string, Two> =>
  Effect.gen(function*() {
    const requested = ofCents(cents)
    const sellerId = "S-1003" as SellerId
    if (cents < 1_000)
      return yield* Effect.fail<Two>(
        { _tag: "BelowMinimum", minimum: ofCents(1_000), requested })
    return yield* Effect.fail<Two>({ _tag: "SellerSuspended", sellerId })
  })

const oneLeft: Effect.Effect<
  string, Extract<PayoutRefused, { _tag: "SellerSuspended" }>
> = check(500).pipe(
  Effect.catchTag("BelowMinimum", (e) =>
    Effect.succeed(`asked for ${e.requested} cents, needs ${e.minimum}`))
)

const noneLeft: Effect.Effect<string> = oneLeft.pipe(
  Effect.catchTag("SellerSuspended", (e) =>
    Effect.succeed(`${e.sellerId} is suspended`))
)
console.log(" ", await Effect.runPromise(noneLeft))

console.log("\n== a defect is not in the type, and catch does not see it")
const defect: Effect.Effect<string> = Effect.sync(() => {
  ofCents(-1)
  return "unreachable"
})
const caught = defect.pipe(Effect.catch(() => Effect.succeed("caught")))
await Effect.runPromise(caught).catch((e) => console.log(`  ${e}`))
