import { Cause, Effect, Exit } from "effect"
import { ofCents, reserve, type Seller, type SellerId } from "../src/domain.ts"

const candles: Seller = {
  id: "S-1004" as SellerId, name: "Small Hours Candles",
  status: "ACTIVE", tier: "STARTER", available: ofCents(6_000)
}

const requestPayout = (cents: number) => Effect.gen(function*() {
  return yield* openPayout(cents)
})
const openPayout = (cents: number) => Effect.gen(function*() {
  return yield* reserveBalance(cents)
})
const reserveBalance = (cents: number) => Effect.gen(function*() {
  return reserve(candles, ofCents(cents))
})

const exit = await Effect.runPromiseExit(requestPayout(48_000))
if (Exit.isFailure(exit)) {
  const defect = Cause.squash(exit.cause) as Error
  console.log(process.argv[2] === "raw"
    ? defect.stack
    : Cause.pretty(exit.cause))
}
