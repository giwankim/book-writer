import { Context, Data, Effect, Layer, Schedule } from "effect"
import { netOf, type Approved, type BankOutcome } from "./domain.ts"

/** We do not know what the bank did. */
export class BankUnavailable
  extends Data.TaggedError("BankUnavailable")<{
    readonly reason: string
  }> {}

export class BankClient extends Context.Service<BankClient, {
  readonly send: (
    payout: Approved
  ) => Effect.Effect<BankOutcome, BankUnavailable>
}>()("BankClient") {}

const unavailable = (reason: string) =>
  Effect.fail(new BankUnavailable({ reason }))

const within = (limit: "2 seconds" | "10 seconds") =>
  Effect.timeoutOrElse({
    duration: limit,
    orElse: () => unavailable(`no answer in ${limit}`)
  })

/** Up to four attempts: at once, then after 100, 200 and 400 ms. */
export const patiently = <A, R>(
  attempt: Effect.Effect<A, BankUnavailable, R>
): Effect.Effect<A, BankUnavailable, R> =>
  attempt.pipe(
    within("2 seconds"),
    Effect.retry({
      schedule: Schedule.exponential("100 millis"),
      times: 3
    })
  )

interface Answer {
  readonly status: number
  readonly body: any
}

function outcomeOf(
  { status, body }: Answer
): Effect.Effect<BankOutcome, BankUnavailable> {
  switch (status) {
    case 200:
      return Effect.succeed({
        _tag: "Accepted", reference: body.reference
      })
    case 422:
      return Effect.succeed({ _tag: "Declined", code: body.code })
    default:
      return unavailable(`HTTP ${status}`)
  }
}

export const httpBankClient = (baseUrl: string) => {
  const call = (path: string, init: RequestInit) =>
    Effect.tryPromise({
      try: async (signal): Promise<Answer> => {
        const url = baseUrl + path
        const response = await fetch(url, { ...init, signal })
        const text = await response.text()
        const body = text ? JSON.parse(text) : {}
        return { status: response.status, body }
      },
      catch: (cause) => new BankUnavailable({ reason: String(cause) })
    })

  const openSession = call("/sessions", { method: "POST" }).pipe(
    within("2 seconds"),
    Effect.flatMap(({ status, body }) =>
      status === 200
        ? Effect.succeed<string>(body.sessionId)
        : unavailable(`HTTP ${status}`))
  )

  const closeSession = (id: string) =>
    call(`/sessions/${id}`, { method: "DELETE" }).pipe(
      within("2 seconds"),
      Effect.ignore
    )

  const transfer = (session: string, payout: Approved) => {
    const { id, memo } = payout.details
    return call(`/sessions/${session}/transfers`, {
      method: "POST",
      headers: { "Idempotency-Key": id },
      body: JSON.stringify({ netCents: netOf(payout.details), memo })
    }).pipe(Effect.flatMap(outcomeOf))
  }

  return BankClient.of({
    send: (payout) =>
      Effect.acquireRelease(openSession, closeSession).pipe(
        Effect.flatMap((session) =>
          patiently(transfer(session, payout))),
        Effect.scoped,
        within("10 seconds")
      )
  })
}

export const bankClientLayer = (baseUrl: string) =>
  Layer.succeed(BankClient, httpBankClient(baseUrl))
