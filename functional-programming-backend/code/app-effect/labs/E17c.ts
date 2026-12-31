import { Effect, Schema, SchemaIssue } from "effect"
import { parseRequest, PayoutBody } from "../src/request.ts"

const good = {
  payoutId: "00000000-0000-4000-8000-000000000480",
  amount: "480.00",
  memo: "December kiln fund"
}
const bad = { payoutId: "nope", amount: "4.8.0", memo: " " }

const issuesOf = (errors: "first" | "all") =>
  Schema.decodeUnknownEffect(PayoutBody, { errors })(bad).pipe(
    Effect.flip,
    Effect.map((e) =>
      SchemaIssue.makeFormatterStandardSchemaV1()(e.issue).issues)
  )

console.log('== errors: "first" (the default)')
console.log(JSON.stringify(await Effect.runPromise(issuesOf("first"))))
console.log('\n== errors: "all"')
console.log(JSON.stringify(await Effect.runPromise(issuesOf("all"))))

console.log("\n== parseRequest, with our field codes")
const cases: Array<[string, unknown]> = [
  ["good", good],
  ["three bad fields", bad],
  ["nothing at all", {}],
  ["amount is a number", { ...good, amount: 480 }],
  ["no cents", { ...good, amount: "480" }],
  ["negative", { ...good, amount: "-1.00" }],
  ["exponent", { ...good, amount: "1e3" }],
  ["36 characters", { ...good, memo: "x".repeat(36) }]
]
for (const [name, body] of cases) {
  const result = await Effect.runPromise(
    parseRequest("S-1002", body).pipe(
      Effect.match({
        onSuccess: (request) => JSON.stringify(request),
        onFailure: ({ errors }) =>
          errors.map((e) => `${e.field}: ${e.code}`).join(", ")
      })
    )
  )
  console.log(`${name.padEnd(20)}${result}`)
}

console.log("\n== the same schema, backwards")
const request = Schema.decodeUnknownSync(PayoutBody)(good)
console.log(request)
console.log(Schema.encodeSync(PayoutBody)(request))
