import { Effect } from "effect"
import type { BankClient } from "../../src/bank.ts"
import type { Payout, PayoutRequest } from "../../src/domain.ts"
import type { PayoutStore } from "../../src/store.ts"
import { requestPayout } from "../../src/workflow.ts"

export const neverFails = (
  request: PayoutRequest
): Effect.Effect<Payout | string, never, PayoutStore | BankClient> =>
  requestPayout(request).pipe(
    Effect.catchTags({
      InvalidRequest: () => Effect.succeed("bad request"),
      SellerNotFound: () => Effect.succeed("who?"),
      PayoutIdReused: () => Effect.succeed("used id"),
      SellerSuspended: () => Effect.succeed("suspended"),
      BelowMinimum: () => Effect.succeed("too small"),
      InsufficientBalance: () => Effect.succeed("too poor")
    })
  )
