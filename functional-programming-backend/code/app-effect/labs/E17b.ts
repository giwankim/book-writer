import { Clock, Effect, Fiber, ManagedRuntime } from "effect"
import { httpBankClient } from "../src/bank.ts"
import {
  formatMoney, ofCents,
  type Approved, type Memo, type PayoutId, type SellerId
} from "../src/domain.ts"
import { appLayer, fixedClock } from "../src/layers.ts"
import { parseRequest } from "../src/request.ts"
import { poolOn, transactionOn } from "../src/store.ts"
import { requestPayout, resendStuck } from "../src/workflow.ts"

const bankUrl = process.env.BANK_URL!
const database = process.env.FAIRGROUND_DB!
const runtime = ManagedRuntime.make(appLayer)
const tomas = "S-1002" as SellerId

const script = (...steps: Array<string>) =>
  fetch(`${bankUrl}/_reset`, { method: "POST" }).then(() =>
    fetch(`${bankUrl}/_script`, {
      method: "POST", body: JSON.stringify(steps)
    }))
const show = async (path: string) =>
  console.log((await (await fetch(bankUrl + path)).text()).trim())

const payoutId = (n: number) =>
  `00000000-0000-4000-8000-${String(n).padStart(12, "0")}`
const ask = (n: number, amount: string) =>
  parseRequest(tomas, {
    payoutId: payoutId(n), amount, memo: "December kiln fund"
  }).pipe(Effect.flatMap(requestPayout))
const later = Effect.provideService(
  Clock.Clock, fixedClock("2026-12-15T10:02:00Z")
)

console.log("== slow, ok: the first attempt runs out of time")
await script("slow", "ok")
console.log((await runtime.runPromise(ask(480, "480.00")))._tag)
await show("/_log")
await show("/_stats")

console.log("\n== down four times: no answer, so it stays Approved")
await script("down", "down", "down", "down")
console.log((await runtime.runPromise(ask(200, "200.00")))._tag)
await show("/_log")
console.log("two minutes later, resendStuck closes",
  await runtime.runPromise(resendStuck.pipe(later)))
console.log((await runtime.runPromise(ask(200, "200.00")))._tag)
await show("/_stats")

console.log("\n== five sends, each interrupted after 300 ms")
const approved: Approved = {
  _tag: "Approved",
  approvedAt: new Date("2026-12-15T10:00:00Z"),
  details: {
    id: payoutId(300) as PayoutId, sellerId: tomas,
    amount: ofCents(48_000), fee: ofCents(480),
    memo: "December kiln fund" as Memo,
    requestedAt: new Date("2026-12-15T10:00:00Z")
  }
}
const bank = httpBankClient(bankUrl)
await script("slow", "slow", "slow", "slow", "slow")
for (let i = 1; i <= 5; i++) {
  await Effect.runPromise(Effect.gen(function*() {
    const fiber = yield* Effect.forkChild(bank.send(approved))
    yield* Effect.sleep("300 millis")
    const asked = performance.now()
    yield* Fiber.interrupt(fiber)
    const took = performance.now() - asked
    console.log(`${i}: stopped, session closed, in ${took.toFixed(0)} ms`)
  }))
}
await show("/_stats")

console.log("\n== six stuck payouts, three at a time")
await Effect.runPromise(Effect.scoped(Effect.gen(function*() {
  const transaction = transactionOn(yield* poolOn(database))
  yield* transaction((tx) =>
    Effect.forEach([1, 2, 3, 4, 5, 6], (n) =>
      tx.insert({
        ...approved,
        details: { ...approved.details, id: payoutId(600 + n) as PayoutId }
      })))
})))
await script()
console.log("closed", await runtime.runPromise(resendStuck.pipe(later)))
await show("/_stats")

console.log("\n== a transaction that writes and does not finish")
await Effect.runPromise(Effect.scoped(Effect.gen(function*() {
  const pool = yield* poolOn(database)
  const transaction = transactionOn(pool)
  const balance = transaction((tx) => tx.lockSeller(tomas)).pipe(
    Effect.map((seller) => formatMoney(seller!.available)))
  const written = (then: Effect.Effect<never, string>) =>
    transaction((tx) => Effect.gen(function*() {
      const seller = yield* tx.lockSeller(tomas)
      yield* tx.save({ ...seller!, available: ofCents(0) })
      return yield* then
    }))
  const report = (what: string) => Effect.gen(function*() {
    const now = yield* balance
    console.log(`${what.padEnd(14)}balance ${now}, connections`
      + ` ${pool.idleCount} idle of ${pool.totalCount}`)
  })

  yield* report("before")
  yield* Effect.flip(written(Effect.fail("refused")))
  yield* report("failure")
  yield* Effect.exit(written(Effect.die(new Error("bug"))))
  yield* report("defect")
  const fiber = yield* Effect.forkChild(written(Effect.never))
  yield* Effect.sleep("100 millis")
  yield* Fiber.interrupt(fiber)
  yield* report("interruption")
})))
await runtime.dispose()
