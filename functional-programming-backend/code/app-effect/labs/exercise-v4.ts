import { Context, Effect, Fiber } from "effect"

export class Bank extends Context.Service<Bank, {
  send: (cents: number) => Effect.Effect<string, Error>
}>()("Bank") {}

export const program = Effect.gen(function*() {
  const fiber = yield* Effect.forkChild((yield* Bank).send(47_520))
  return yield* Fiber.join(fiber)
}).pipe(Effect.catch(() => Effect.succeed("no answer")))
