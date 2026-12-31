import { once } from "node:events"
import { createServer } from "node:http"
import type { AddressInfo } from "node:net"
import { Effect, Fiber } from "effect"

// A server that never answers, and says so when a caller hangs up.
const server = createServer((_, res) => {
  res.on("close", () => console.log("  the server saw the caller hang up"))
}).listen(0)
await once(server, "listening")
const url = `http://localhost:${(server.address() as AddressInfo).port}`

const interruptAfter100ms = (call: Effect.Effect<unknown, unknown>) =>
  Effect.gen(function*() {
    const fiber = yield* Effect.forkChild(call)
    yield* Effect.sleep("100 millis")
    yield* Fiber.interrupt(fiber)
    console.log("  the fiber has stopped")
    yield* Effect.sleep("200 millis")
  })

console.log("== fetch(url)")
await Effect.runPromise(interruptAfter100ms(
  Effect.tryPromise(() => fetch(url))
))
console.log("  200 ms later the request is still open")

console.log("== fetch(url, { signal })")
await Effect.runPromise(interruptAfter100ms(
  Effect.tryPromise((signal) => fetch(url, { signal }))
))
process.exit()
