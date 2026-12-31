import { Context, Effect, Exit, Layer } from "effect"
import { Pool, type PoolClient } from "pg"
import {
  ofCents,
  type Approved, type Memo, type Money, type Opened, type Payout,
  type PayoutDetails, type PayoutId, type Seller, type SellerId
} from "./domain.ts"

/** What can be asked of the database, and only inside a transaction. */
export interface PayoutTx {
  lockSeller(id: SellerId): Effect.Effect<Seller | undefined>
  findPayout(id: PayoutId): Effect.Effect<Payout | undefined>
  usedSince(id: SellerId, from: Date, until: Date): Effect.Effect<Money>
  insert(payout: Opened): Effect.Effect<void>
  update(payout: Payout): Effect.Effect<void>
  save(seller: Seller): Effect.Effect<void>
  stuckApproved(before: Date): Effect.Effect<ReadonlyArray<Approved>>
}

export class PayoutStore extends Context.Service<PayoutStore, {
  /** Commits a success. Rolls back a failure, a defect or an interruption. */
  readonly transaction: <A, E, R>(
    work: (tx: PayoutTx) => Effect.Effect<A, E, R>
  ) => Effect.Effect<A, E, R>
}>()("PayoutStore") {}

export const transactionOn = (pool: Pool) =>
  <A, E, R>(work: (tx: PayoutTx) => Effect.Effect<A, E, R>) =>
    Effect.acquireUseRelease(
      Effect.promise(() => pool.connect()),
      (client) =>
        run(client, "begin").pipe(
          Effect.andThen(() => work(payoutTx(client)))
        ),
      (client, exit) =>
        Effect.promise(() => finish(client, Exit.isSuccess(exit)))
    )

/** Ends the transaction and gives the connection back, or destroys it. */
async function finish(client: PoolClient, succeeded: boolean) {
  try {
    await client.query(succeeded ? "commit" : "rollback")
    client.release()
  } catch (broken) {
    client.release(true)
    throw broken
  }
}

/**
 * One statement. A rejected promise becomes a defect. The driver runs one
 * statement at a time, so an interruption waits for this one to end.
 */
const run = (client: PoolClient, sql: string, values: Array<unknown> = []) =>
  Effect.uninterruptible(
    Effect.promise(() => client.query(sql, values))
  )

const payoutTx = (client: PoolClient): PayoutTx => ({
  lockSeller: (id) =>
    run(client, "select * from sellers where id = $1 for update", [id]).pipe(
      Effect.map(({ rows }) => rows[0] && sellerFrom(rows[0]))
    ),

  findPayout: (id) =>
    run(client, "select * from payouts where id = $1", [id]).pipe(
      Effect.map(({ rows }) => rows[0] && payoutFrom(rows[0]))
    ),

  usedSince: (id, from, until) =>
    run(client, `
      select coalesce(sum(amount_cents), 0) as used from payouts
      where seller_id = $1 and requested_at >= $2 and requested_at < $3
        and status not in ('REJECTED', 'FAILED')`,
      [id, from, until]
    ).pipe(Effect.map(({ rows }) => cents(rows[0].used))),

  insert: (payout) => {
    const { id, sellerId, amount, fee, memo, requestedAt } = payout.details
    const row = columnsOf(payout)
    return run(client, `
      insert into payouts (id, seller_id, status, amount_cents, fee_cents,
                           memo, requested_at, approved_at)
      values ($1, $2, $3, $4, $5, $6, $7, $8)`,
      [id, sellerId, row.status, amount, fee, memo, requestedAt, row.approvedAt]
    ).pipe(Effect.asVoid)
  },

  update: (payout) => {
    const row = columnsOf(payout)
    return run(client, `
      update payouts set status = $2, approved_at = $3, closed_at = $4,
                         bank_reference = $5, reason = $6
      where id = $1`,
      [payout.details.id, row.status, row.approvedAt, row.closedAt,
        row.bankReference, row.reason]
    ).pipe(Effect.asVoid)
  },

  save: (seller) =>
    run(client, "update sellers set available_cents = $2 where id = $1",
      [seller.id, seller.available]
    ).pipe(Effect.asVoid),

  stuckApproved: (before) =>
    run(client, `
      select * from payouts
      where status = 'APPROVED' and approved_at < $1 order by approved_at`,
      [before]
    ).pipe(Effect.map(({ rows }) =>
      rows.map(payoutFrom).filter((payout) => payout._tag === "Approved")
    ))
})

/** Postgres sends a bigint as text, because it may not fit a number. */
const cents = (text: string): Money => ofCents(Number(text))

interface SellerRow {
  id: string
  name: string
  status: Seller["status"]
  tier: Seller["tier"]
  available_cents: string
}

const sellerFrom = (row: SellerRow): Seller => ({
  id: row.id as SellerId,
  name: row.name,
  status: row.status,
  tier: row.tier,
  available: cents(row.available_cents)
})

interface PayoutRow {
  id: string
  seller_id: string
  status: string
  amount_cents: string
  fee_cents: string
  memo: string
  requested_at: Date
  approved_at: Date | null
  closed_at: Date | null
  bank_reference: string | null
  reason: string | null
}

function payoutFrom(row: PayoutRow): Payout {
  const details: PayoutDetails = {
    id: row.id as PayoutId,
    sellerId: row.seller_id as SellerId,
    amount: cents(row.amount_cents),
    fee: cents(row.fee_cents),
    memo: row.memo as Memo,
    requestedAt: row.requested_at
  }
  const needed = <A>(value: A | null): A => {
    if (value === null) throw new Error(`payout ${row.id}: missing column`)
    return value
  }
  switch (row.status) {
    case "IN_REVIEW":
      return { _tag: "InReview", details }
    case "APPROVED":
      return { _tag: "Approved", details, approvedAt: needed(row.approved_at) }
    case "REJECTED":
      return {
        _tag: "Rejected", details,
        reason: needed(row.reason), closedAt: needed(row.closed_at)
      }
    case "PAID":
      return {
        _tag: "Paid", details, approvedAt: needed(row.approved_at),
        bankReference: needed(row.bank_reference),
        closedAt: needed(row.closed_at)
      }
    case "FAILED":
      return {
        _tag: "Failed", details, approvedAt: needed(row.approved_at),
        code: needed(row.reason), closedAt: needed(row.closed_at)
      }
    default:
      throw new Error(`payout ${row.id}: unknown status ${row.status}`)
  }
}

export type PayoutStatus =
  "IN_REVIEW" | "APPROVED" | "REJECTED" | "PAID" | "FAILED"

interface Columns {
  readonly status: PayoutStatus
  readonly approvedAt?: Date
  readonly closedAt?: Date
  readonly bankReference?: string
  readonly reason?: string
}

/** The columns that depend on the state. An absent one is stored as null. */
export function columnsOf(payout: Payout): Columns {
  switch (payout._tag) {
    case "InReview":
      return { status: "IN_REVIEW" }
    case "Approved":
      return { status: "APPROVED", approvedAt: payout.approvedAt }
    case "Rejected":
      return {
        status: "REJECTED", reason: payout.reason, closedAt: payout.closedAt
      }
    case "Paid":
      return {
        status: "PAID", approvedAt: payout.approvedAt,
        bankReference: payout.bankReference, closedAt: payout.closedAt
      }
    case "Failed":
      return {
        status: "FAILED", approvedAt: payout.approvedAt,
        reason: payout.code, closedAt: payout.closedAt
      }
  }
}

const openPool = (database: string) => Effect.sync(() => {
  const pool = new Pool({
    host: "localhost", port: 5433, database,
    user: "fairground", password: "fairground"
  })
  // Without a listener, Node treats a lost connection as fatal. The next
  // statement on that connection still fails, and `finish` destroys it.
  const report = (lost: Error) => console.error(lost.message)
  pool.on("error", report)
  pool.on("connect", (client) => client.on("error", report))
  return pool
})

export const poolOn = (database: string) =>
  Effect.acquireRelease(
    openPool(database),
    (pool) => Effect.promise(() => pool.end())
  )

export const payoutStoreLayer = (database: string) =>
  Layer.effect(PayoutStore, poolOn(database).pipe(
    Effect.map((pool) => ({ transaction: transactionOn(pool) }))
  ))
