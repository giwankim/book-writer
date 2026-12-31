import {
  Effect, Schema, SchemaIssue, SchemaTransformation
} from "effect"
import {
  formatMoney, isMoney, ofCents,
  type InvalidRequest, type Memo, type PayoutId,
  type PayoutRequest, type SellerId
} from "./domain.ts"

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i
const DECIMAL = /^\d{1,13}(\.\d{1,2})?$/
const NOT_BLANK = /\S/
const MAX_MEMO = 35

/** A string field that must match. `code` is what the caller sees. */
const text = (pattern: RegExp, code: string) =>
  Schema.String.pipe(
    Schema.annotate({ message: code }),
    Schema.check(Schema.isPattern(pattern, { message: code }).abort()),
    Schema.annotateKey({ messageMissingKey: code })
  )

function centsOf(decimal: string): number {
  const [dollars, cents = ""] = decimal.split(".")
  return Number(dollars + cents.padEnd(2, "0"))
}

const PayoutIdText = text(UUID, "not-a-uuid").pipe(
  Schema.decode(SchemaTransformation.toLowerCase()),
  Schema.refine((s): s is PayoutId => UUID.test(s))
)

const MoneyText = text(DECIMAL, "not-a-decimal").pipe(
  Schema.decodeTo(
    Schema.Number,
    SchemaTransformation.transform({
      decode: centsOf,
      encode: (cents) => formatMoney(ofCents(cents))
    })
  ),
  Schema.refine(isMoney),
  Schema.annotateKey({ messageMissingKey: "not-a-decimal" })
)

const MemoText = text(NOT_BLANK, "blank").pipe(
  Schema.refine(
    (s): s is Memo => s.length <= MAX_MEMO,
    { message: "too-long" }
  )
)

export const PayoutBody = Schema.Struct({
  payoutId: PayoutIdText,
  amount: MoneyText,
  memo: MemoText
})

const decodeBody = Schema.decodeUnknownEffect(PayoutBody, {
  errors: "all"
})
const listIssues = SchemaIssue.makeFormatterStandardSchemaV1()

const invalid = (error: Schema.SchemaError): InvalidRequest => ({
  _tag: "InvalidRequest",
  errors: listIssues(error.issue).issues.map((issue) => ({
    field: String(issue.path?.[0] ?? "body"),
    code: issue.message
  }))
})

export const parseRequest = (
  sellerId: string,
  raw: unknown
): Effect.Effect<PayoutRequest, InvalidRequest> =>
  decodeBody(raw).pipe(
    Effect.map((body) => ({ ...body, sellerId: sellerId as SellerId })),
    Effect.mapError(invalid)
  )
