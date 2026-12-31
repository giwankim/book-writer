import {
  createServer, type IncomingMessage, type ServerResponse
} from "node:http"
import { text } from "node:stream/consumers"
import { Effect, ManagedRuntime } from "effect"
import {
  formatMoney, netOf, type Payout, type PayoutRefused, type PayoutRequest
} from "./domain.ts"
import { appLayer } from "./layers.ts"
import { parseRequest } from "./request.ts"
import { columnsOf, PayoutStore } from "./store.ts"
import { requestPayout, resendStuck } from "./workflow.ts"

interface Reply {
  readonly status: number
  readonly body: object
}

// Built once. Every request shares its pool and its bank client.
const runtime = ManagedRuntime.make(appLayer)

const wasKnown = (request: PayoutRequest) =>
  PayoutStore.use((store) =>
    store.transaction((tx) => tx.findPayout(request.payoutId))
  ).pipe(Effect.map((payout) => payout !== undefined))

const postPayout = (sellerId: string, body: unknown) =>
  Effect.gen(function*() {
    const request = yield* parseRequest(sellerId, body)
    const known = yield* wasKnown(request)
    const payout = yield* requestPayout(request)
    return show(payout, known)
  }).pipe(
    Effect.catch((refused) => Effect.succeed(explain(refused)))
  )

async function handlePayouts(
  sellerId: string,
  req: IncomingMessage,
  res: ServerResponse
) {
  const body = readBody(await text(req))
  const reply = await runtime.runPromise(postPayout(sellerId, body))
  send(res, reply)
}

/** A body we cannot read is a body with every field missing. */
function readBody(json: string): unknown {
  try {
    const body: unknown = JSON.parse(json)
    return typeof body === "object" && !Array.isArray(body) ? body ?? {} : {}
  } catch {
    return {}
  }
}

/** 200 if we had it already, 202 if the bank has not answered, or 201. */
function show(payout: Payout, known: boolean): Reply {
  const { details } = payout
  const open = payout._tag === "InReview" || payout._tag === "Approved"
  return {
    status: known ? 200 : open ? 202 : 201,
    body: {
      payoutId: details.id,
      sellerId: details.sellerId,
      status: columnsOf(payout).status,
      amount: formatMoney(details.amount),
      fee: formatMoney(details.fee),
      net: formatMoney(netOf(details)),
      ...(payout._tag === "Paid" && { bankReference: payout.bankReference })
    }
  }
}

function explain(refused: PayoutRefused): Reply {
  switch (refused._tag) {
    case "InvalidRequest":
      return problem(400, "Invalid request", { errors: refused.errors })
    case "SellerNotFound":
      return problem(404, "Seller not found", { sellerId: refused.sellerId })
    case "PayoutIdReused":
      return problem(409, "Payout id reused", { payoutId: refused.payoutId })
    case "SellerSuspended":
      return problem(409, "Seller suspended", { sellerId: refused.sellerId })
    case "BelowMinimum":
      return problem(422, "Below minimum", {
        minimum: formatMoney(refused.minimum),
        requested: formatMoney(refused.requested)
      })
    case "InsufficientBalance":
      return problem(409, "Insufficient balance", {
        available: formatMoney(refused.available),
        requested: formatMoney(refused.requested)
      })
    case "MonthlyLimitExceeded":
      return problem(409, "Monthly limit exceeded", {
        limit: formatMoney(refused.limit),
        used: formatMoney(refused.used),
        requested: formatMoney(refused.requested)
      })
  }
}

const problem = (status: number, title: string, details: object): Reply => ({
  status,
  body: {
    type: `/problems/${title.toLowerCase().replaceAll(" ", "-")}`,
    title, status, ...details
  }
})

function send(res: ServerResponse, { status, body }: Reply) {
  const type = status >= 400 ? "application/problem+json" : "application/json"
  res.writeHead(status, { "Content-Type": type }).end(JSON.stringify(body))
}

const server = createServer((req, res) => {
  const [, sellerId] = /^\/sellers\/([^/?]+)\/payouts$/.exec(req.url ?? "") ?? []
  if (req.method !== "POST" || !sellerId)
    return send(res, problem(404, "Not found", {}))

  handlePayouts(sellerId, req, res).catch((defect) => {
    console.error(defect)
    send(res, problem(500, "Internal server error", {}))
  })
})

const sweep = setInterval(() => {
  runtime.runPromise(resendStuck).catch(console.error)
}, 60_000)

process.once("SIGTERM", () => {
  clearInterval(sweep)
  server.close(() => runtime.dispose())
})

server.listen(Number(process.env.PORT ?? 8084))
