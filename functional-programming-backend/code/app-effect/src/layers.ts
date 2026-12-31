import { Clock, Effect, Layer } from "effect"
import { bankClientLayer } from "./bank.ts"
import { payoutStoreLayer } from "./store.ts"

/** Tells one fixed time. Sleeping and measuring still take real time. */
export function fixedClock(now: string): Clock.Clock {
  const real = Clock.Clock.defaultValue()
  const millis = Date.parse(now)
  const nanos = BigInt(millis) * 1_000_000n
  return {
    currentTimeMillisUnsafe: () => millis,
    currentTimeMillis: Effect.succeed(millis),
    currentTimeNanosUnsafe: () => nanos,
    currentTimeNanos: Effect.succeed(nanos),
    monotonicTimeNanosUnsafe: () => real.monotonicTimeNanosUnsafe(),
    monotonicTimeNanos: real.monotonicTimeNanos,
    sleep: (duration) => real.sleep(duration)
  }
}

const {
  FAIRGROUND_DB = "fairground",
  BANK_URL = "http://localhost:9090",
  FAIRGROUND_NOW
} = process.env

const clock = FAIRGROUND_NOW
  ? Layer.succeed(Clock.Clock, fixedClock(FAIRGROUND_NOW))
  : Layer.empty

export const appLayer = Layer.mergeAll(
  payoutStoreLayer(FAIRGROUND_DB),
  bankClientLayer(BANK_URL),
  clock
)
