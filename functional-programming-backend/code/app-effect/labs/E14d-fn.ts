import { Cause, Effect, Exit } from "effect"
import { ofCents, reserve, type Seller, type SellerId } from "../src/domain.ts"

const candles: Seller = {
  id: "S-1004" as SellerId, name: "Small Hours Candles",
  status: "ACTIVE", tier: "STARTER", available: ofCents(6_000)
}

const requestPayout = Effect.fn("requestPayout")(function*(cents: number) {
  return yield* openPayout(cents)
})
const openPayout = Effect.fn("openPayout")(function*(cents: number) {
  return yield* reserveBalance(cents)
})
const reserveBalance = Effect.fn("reserveBalance")(function*(cents: number) {
  return reserve(candles, ofCents(cents))
})

const exit = await Effect.runPromiseExit(requestPayout(48_000))
if (Exit.isFailure(exit)) console.log(Cause.pretty(exit.cause))
