# Integration notes (orchestrator only)

## Block 6-7
- Ch 6 own-executor bean: writer invented `ThreadPoolTaskExecutor receiptExecutor()`; the code that ran is now in captures/V21-own-executor.txt (`Executor receiptExecutor()`, core pool size 4). Book should match the run.
- Ch 6 opening asks the reader to start with `PROPAGATE_CONTEXT=false`, because the example's final state keeps the receipt's trace ID. Ch 5's closing must fit this.
- Ch 7 says "as Chapter 3 explained" about each label combination being a new time series: confirm in Ch 3.
- `patch -p1` and `patch -R -p1` were tested for all three patches: clean.

## Block 4-5
- Ch 5 ends with the search that returns three lines, all with a trace ID, and asks what happens when a line comes out without one. Ch 6 must open the `PROPAGATE_CONTEXT=false` case as a new situation, not as the result of that search.
- Ch 4: one failed order is not enough to move the error-ratio line (`rate()` needs growth between two scrapes). Ch 7, 8 must not contradict this.
- Ch 4 failure exercise (`faults.sh 0 1 0`, `load.sh 5 60`) describes expected behavior; no run is claimed.
- Labels of failed orders: captures/V06-error-labels.txt.
- References to add: OWASP Docker Security Cheat Sheet.

## Block 1-3
- Ch 1: customer tried to buy Ethiopian beans three times on Sunday night; developer reads the message Monday morning. Four questions: "how many, since when, where, and why". Ch 10 returns to these in this order.
- Ch 3 habit, exact wording: "Send one, see one: after you add or change any instrumentation, send one request and look for its signal at the destination."
- V06's 1.7 orders/s is a 5-minute rate over an 80 s load (really about 4.6/s). No chapter may call 1.7 the load rate.
- `up` dropping to 0 is now in captures/V05-scrape.txt.

## Fact-check carry-overs
- "The same setup in every language" for the OpenTelemetry Java agent is WRONG (the agent is JVM-only). Ch 6 corrected; Ch 10 must agree.
- Ch 3: the 1.7 orders/s passage mentions earlier test orders just before the restart section; keep that order.
- Ch 7: the Woowahan Bros post is from 2019; the incident was the December before.
- Ch 1 opening: order failed "last night" (Sunday), but "yesterday's deployment" erased the logs. Change to "this morning's deployment" and check Ch 10's return to the story.

## Block 8-10
- Burn-rate alert: 32 s because of short history; about a minute and a half with a full hour (arithmetic). Ch 8 and 9 must agree.
- Price of the Ch 9 fix: failed payments leave orders PENDING (captures/V19-pending-orders.txt).
- Ch 10's ending answers the customer's question from Ch 1 ("Did I just pay for three bags, or for none?"). Keep that line in Ch 1.
- Ch 10 points to Appendix B for renamed properties. Alertmanager configuration page is a new reference.
- dashboard-normal.png and dashboard-incident.png are final (13:05, 13:04).
- New reference: https://news.ycombinator.com/item?id=39531882 (wiseguyeh, 2024-02-27), Ch 10.
- Burn-rate alert beats the simple alert either way (about 84 s + delays against about 144 s with a full hour); short history explains only the 32 s.
- Ch 4 calls the 12 ms median "last five minutes" and the 13 ms average "raw counters": different sets of orders; keep both qualifiers.
- "yesterday's deployment" in Ch 1 is still open (see above).
- Ch 9's "Next" sentences about `CannotGetJdbcConnectionException`: not run, keep that note.

## Example published (user's request)
- https://github.com/giwankim/spring-boot-observability-example (public). Appendix A becomes a link, clone/start commands and a file list.
- config.alloy changed: `refresh_interval = "5s"` (captures/V07-alloy-discovery.txt). Ch 5 prints this file in full and must match.
