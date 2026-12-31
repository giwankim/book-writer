import { Clock, Effect } from "effect"
import { BankClient } from "./bank.ts"
import {
  decide, matches, monthOf, release, reserve, settle,
  type Approved, type BankOutcome, type Payout,
  type PayoutRefused, type PayoutRequest, type Result
} from "./domain.ts"
import { PayoutStore, type PayoutTx } from "./store.ts"

/** What is left to do once the first transaction has committed. */
type NextStep =
  | { readonly _tag: "CallBank"; readonly payout: Approved }
  | { readonly _tag: "Reply"; readonly payout: Payout }

const currentTime = Clock.currentTimeMillis.pipe(
  Effect.map((millis) => new Date(millis))
)

const refuse = (reason: PayoutRefused) => Effect.fail(reason)

/** The core's Result, on Effect's two channels. */
const fromResult = <E, A>(result: Result<E, A>): Effect.Effect<A, E> =>
  result._tag === "Ok"
    ? Effect.succeed(result.value)
    : Effect.fail(result.error)

export const requestPayout = (
  request: PayoutRequest
): Effect.Effect<Payout, PayoutRefused, PayoutStore | BankClient> =>
  Effect.gen(function*() {
    const store = yield* PayoutStore
    const now = yield* currentTime
    const next = yield* store.transaction((tx) =>
      open(tx, request, now))
    return next._tag === "CallBank"
      ? yield* sendAndSettle(next.payout)
      : next.payout
  })

const open = (
  tx: PayoutTx,
  request: PayoutRequest,
  now: Date
): Effect.Effect<NextStep, PayoutRefused> =>
  Effect.gen(function*() {
    const { payoutId, sellerId, amount } = request

    const seller = yield* tx.lockSeller(sellerId)
    if (!seller)
      return yield* refuse({ _tag: "SellerNotFound", sellerId })

    const known = yield* tx.findPayout(payoutId)
    if (known && !matches(known, request))
      return yield* refuse({ _tag: "PayoutIdReused", payoutId })
    if (known) return { _tag: "Reply", payout: known }

    const { from, until } = monthOf(now)
    const used = yield* tx.usedSince(sellerId, from, until)
    const payout = yield* fromResult(decide(request, seller, used, now))

    yield* tx.insert(payout)
    yield* tx.save(reserve(seller, amount))
    return payout._tag === "Approved"
      ? { _tag: "CallBank", payout }
      : { _tag: "Reply", payout }
  })

/** No answer is not a failure: the money may have moved. */
const sendAndSettle = (
  approved: Approved
): Effect.Effect<Payout, never, PayoutStore | BankClient> =>
  Effect.gen(function*() {
    const bank = yield* BankClient
    const store = yield* PayoutStore
    const outcome = yield* bank.send(approved)
    const now = yield* currentTime
    return yield* store.transaction((tx) =>
      record(tx, approved, outcome, now))
  }).pipe(
    Effect.catchTag("BankUnavailable", () => Effect.succeed(approved))
  )

/** Someone else may have closed it meanwhile, so read it again. */
const record = (
  tx: PayoutTx,
  sent: Approved,
  outcome: BankOutcome,
  now: Date
): Effect.Effect<Payout> =>
  Effect.gen(function*() {
    const { id, sellerId, amount } = sent.details
    const seller = yield* tx.lockSeller(sellerId)
    const current = yield* tx.findPayout(id)
    if (!seller || !current)
      return yield* Effect.die(new Error(`payout ${id} is gone`))
    if (current._tag !== "Approved") return current

    const settled = settle(current, outcome, now)
    yield* tx.update(settled)
    if (settled._tag === "Failed")
      yield* tx.save(release(seller, amount))
    return settled
  })

const STUCK_AFTER = 60_000

/** Sends stuck payouts again, three at a time. Counts the closed. */
export const resendStuck: Effect.Effect<
  number, never, PayoutStore | BankClient
> = Effect.gen(function*() {
  const store = yield* PayoutStore
  const now = yield* currentTime
  const before = new Date(now.getTime() - STUCK_AFTER)
  const stuck = yield* store.transaction((tx) =>
    tx.stuckApproved(before))
  const sent = yield* Effect.forEach(stuck, sendAndSettle, {
    concurrency: 3
  })
  return sent.filter((payout) => payout._tag !== "Approved").length
})
