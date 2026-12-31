import { Effect } from "effect"
import { payoutStoreLayer } from "../../src/store.ts"
import { resendStuck } from "../../src/workflow.ts"

const program = resendStuck.pipe(
  Effect.provide(payoutStoreLayer("fairground"))
)

await Effect.runPromise(program)
