// The payout rules. This file imports nothing.

/** A string or number that has been checked and may now carry a name. */
type Brand<T, Name> = T & { readonly __brand: Name }

export type SellerId = Brand<string, "SellerId">
export type PayoutId = Brand<string, "PayoutId">
/** One to 35 characters of text that will appear on the bank statement. */
export type Memo = Brand<string, "Memo">
/** US dollars, counted in whole cents. Never negative. */
export type Money = Brand<number, "Money">

export type Result<E, A> =
  | { readonly _tag: "Ok"; readonly value: A }
  | { readonly _tag: "Err"; readonly error: E }

export const ok = <A>(value: A): Result<never, A> => ({ _tag: "Ok", value })
export const err = <E>(error: E): Result<E, never> => ({ _tag: "Err", error })

export interface Seller {
  readonly id: SellerId
  readonly name: string
  readonly status: "ACTIVE" | "SUSPENDED"
  readonly tier: "STARTER" | "ESTABLISHED"
  readonly available: Money
}

export interface PayoutRequest {
  readonly payoutId: PayoutId
  readonly sellerId: SellerId
  readonly amount: Money
  readonly memo: Memo
}

export interface PayoutDetails {
  readonly id: PayoutId
  readonly sellerId: SellerId
  readonly amount: Money
  readonly fee: Money
  readonly memo: Memo
  readonly requestedAt: Date
}

export interface InReview {
  readonly _tag: "InReview"
  readonly details: PayoutDetails
}
export interface Approved {
  readonly _tag: "Approved"
  readonly details: PayoutDetails
  readonly approvedAt: Date
}
export interface Rejected {
  readonly _tag: "Rejected"
  readonly details: PayoutDetails
  readonly reason: string
  readonly closedAt: Date
}
export interface Paid {
  readonly _tag: "Paid"
  readonly details: PayoutDetails
  readonly approvedAt: Date
  readonly bankReference: string
  readonly closedAt: Date
}
export interface Failed {
  readonly _tag: "Failed"
  readonly details: PayoutDetails
  readonly approvedAt: Date
  readonly code: string
  readonly closedAt: Date
}

/** What a decision can produce. */
export type Opened = InReview | Approved
/** What a bank's answer can produce. */
export type Settled = Paid | Failed
export type Payout = Opened | Rejected | Settled

export interface FieldError {
  readonly field: string
  readonly code: string
}

export interface InvalidRequest {
  readonly _tag: "InvalidRequest"
  readonly errors: ReadonlyArray<FieldError>
}

export type PayoutRefused =
  | InvalidRequest
  | { readonly _tag: "SellerNotFound"; readonly sellerId: SellerId }
  | { readonly _tag: "PayoutIdReused"; readonly payoutId: PayoutId }
  | { readonly _tag: "SellerSuspended"; readonly sellerId: SellerId }
  | {
      readonly _tag: "BelowMinimum"
      readonly minimum: Money
      readonly requested: Money
    }
  | {
      readonly _tag: "InsufficientBalance"
      readonly available: Money
      readonly requested: Money
    }
  | {
      readonly _tag: "MonthlyLimitExceeded"
      readonly limit: Money
      readonly used: Money
      readonly requested: Money
    }

export type BankOutcome =
  | { readonly _tag: "Accepted"; readonly reference: string }
  | { readonly _tag: "Declined"; readonly code: string }

export const isMoney = (n: number): n is Money => Number.isSafeInteger(n) && n >= 0

export function ofCents(cents: number): Money {
  if (!isMoney(cents)) throw new RangeError(`not an amount of money: ${cents}`)
  return cents
}

export function formatMoney(amount: Money): string {
  const digits = String(amount).padStart(3, "0")
  return `${digits.slice(0, -2)}.${digits.slice(-2)}`
}

export const MINIMUM = ofCents(1_000)
export const REVIEW_FROM = ofCents(200_000)
export const MONTHLY_LIMIT = {
  STARTER: ofCents(500_000),
  ESTABLISHED: ofCents(5_000_000)
}
const MIN_FEE = 50
const MAX_FEE = 2_000

export const reserve = (seller: Seller, amount: Money): Seller =>
  ({ ...seller, available: ofCents(seller.available - amount) })

export const release = (seller: Seller, amount: Money): Seller =>
  ({ ...seller, available: ofCents(seller.available + amount) })

/** One percent, rounded half up to the cent, between $0.50 and $20.00. */
export function feeFor(amount: Money): Money {
  const onePercent = Math.floor((amount + 50) / 100)
  return ofCents(Math.min(Math.max(onePercent, MIN_FEE), MAX_FEE))
}

export const netOf = (details: PayoutDetails): Money =>
  ofCents(details.amount - details.fee)

/** The UTC calendar month that contains `now`. */
export function monthOf(now: Date): { from: Date; until: Date } {
  const year = now.getUTCFullYear()
  const month = now.getUTCMonth()
  return {
    from: new Date(Date.UTC(year, month)),
    until: new Date(Date.UTC(year, month + 1))
  }
}

export function decide(
  request: PayoutRequest,
  seller: Seller,
  usedThisMonth: Money,
  now: Date
): Result<PayoutRefused, Opened> {
  const requested = request.amount
  const available = seller.available
  const limit = MONTHLY_LIMIT[seller.tier]

  if (seller.status !== "ACTIVE")
    return err({ _tag: "SellerSuspended", sellerId: seller.id })
  if (requested < MINIMUM)
    return err({ _tag: "BelowMinimum", minimum: MINIMUM, requested })
  if (requested > available)
    return err({ _tag: "InsufficientBalance", available, requested })
  if (usedThisMonth + requested > limit)
    return err({
      _tag: "MonthlyLimitExceeded", limit, used: usedThisMonth, requested
    })

  const details: PayoutDetails = {
    id: request.payoutId,
    sellerId: seller.id,
    amount: requested,
    fee: feeFor(requested),
    memo: request.memo,
    requestedAt: now
  }
  return ok(requested >= REVIEW_FROM
    ? { _tag: "InReview", details }
    : { _tag: "Approved", details, approvedAt: now })
}

export const approve = (payout: InReview, now: Date): Approved =>
  ({ _tag: "Approved", details: payout.details, approvedAt: now })

export const reject = (payout: InReview, reason: string, now: Date): Rejected =>
  ({ _tag: "Rejected", details: payout.details, reason, closedAt: now })

export function settle(
  payout: Approved,
  outcome: BankOutcome,
  now: Date
): Settled {
  const { details, approvedAt } = payout
  switch (outcome._tag) {
    case "Accepted":
      return {
        _tag: "Paid", details, approvedAt,
        bankReference: outcome.reference, closedAt: now
      }
    case "Declined":
      return {
        _tag: "Failed", details, approvedAt,
        code: outcome.code, closedAt: now
      }
  }
}

/** Is this the payout that the same request would have opened? */
export const matches = (payout: Payout, request: PayoutRequest): boolean =>
  payout.details.sellerId === request.sellerId &&
  payout.details.amount === request.amount &&
  payout.details.memo === request.memo
