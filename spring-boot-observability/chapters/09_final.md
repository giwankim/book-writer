# Chapter 9. One Incident, from Alert to Fix

It is 12:46:07, and `OrdersHighErrorRatio` is firing. "Customers cannot order: 38.69% of orders fail." The clock is running, and it is your turn.

This is the incident we have been preparing for since Chapter 1. You can cause it yourself. Start the load in one terminal, wait a minute, and then make every payment take three seconds:

```bash
./scripts/load.sh 10 600       # terminal 1
./scripts/faults.sh 3000 0 0   # terminal 2
```

All the times and numbers below come from one run on our laptop. The script managed about nine orders per second, and we let it run for seven minutes. (`OrdersErrorBudgetBurnFast` had already fired two minutes earlier, for the reasons in Chapter 8. We follow the simpler alert here.) Your numbers will differ, but the shape should be the same. Pretend for now that you never saw the second command.

## Two minutes of looking

The runbook from Chapter 8 says to open the dashboard first.

![The Order Service dashboard from 12:42 to 12:46. At about 12:43:45 the pool reaches 10 active connections with about 18 requests waiting, and latency jumps to around five seconds. Just after that, the error ratio starts climbing toward 40 percent. The JVM panel stays flat.](example/captures/dashboard-incident.png)

Figure 1. The dashboard during the incident. The pool fills up first, and the errors follow.

Start with *since when*. The latency, error and pool panels were all flat until about 12:43:30, and then they moved almost together. The JVM panel barely changed, so we can put memory and garbage collection aside.

The alert was a little polite. Its 38.69% is an average over five minutes, and part of those five minutes was still healthy. Over the last minute alone, 5.5 orders per second failed and 3.3 succeeded, so about 62% of orders were being turned away. When an alert has just fired, expect the present to be worse than the number in the message.

The same five-minute window explains why the paid-orders line keeps rising through the incident. We had started the load only a minute before the fault, so the window was still filling up. It does show that some customers get through.

p95 stands at 5.4 seconds. The connection pool panel shows all 10 connections in use and 17 or 18 requests waiting for one. The service is up, because it is answering. The runbook also asks whether anything was deployed or changed. Nothing was.

So we know that this is real, when it began, and that it affects many orders but not all of them. We have an odd fact about the pool. We don't have a cause yet.

## The log points at the database

Next, the errors. In Grafana we run the query from the runbook, `{service_name="order-service"} | json | log_level="ERROR"`, and find the same line hundreds of times. Here are the fields that matter:

```json
{
  "timestamp": "2026-12-24T03:46:09.745246379Z",
  "level": "ERROR",
  "message": "No database connection available",
  "traceId": "eb586df61cd36019107f51b36e29a90e",
  "error": "Could not open JDBC Connection for transaction",
  "type": "org.springframework.transaction.CannotCreateTransactionException"
}
```

(Log times are in UTC, nine hours behind the clock on our wall. Mixing the two up is a classic way to lose ten minutes.)

Further down in the stack trace, HikariCP, the connection pool, says it plainly:

```text
Caused by: java.sql.SQLTransientConnectionException: HikariPool-1 - Connection is not available, request timed out after 2000ms (total=10, active=10, idle=0, waiting=17)
```

Ten connections, all busy, 17 requests waiting, and one of them has given up after two seconds. This matches the dashboard exactly, and it suggests an easy answer: the pool is too small, so make it bigger.

Hold that thought. The message tells us that connections ran out. It doesn't say who is holding them, or why.

## Two traces tell the rest

The runbook asks for the trace of one failed order and one slow one. The failed trace contains a single span:

```text
order-service	http post /orders	2002 ms
```

Two seconds of waiting, and then a 503. No call to payments appears, so this order never got that far. Now an order that was slow but successful:

![Trace of a slow order in Grafana. The order request takes 4.96 seconds. Nothing is recorded for almost the first two seconds, then the payment call fills the remaining three.](example/captures/trace-slow-order.png)

Figure 2. A slow order that succeeded: a gap of almost two seconds, then three seconds in payments.

The payment service took three seconds to answer, and that accounts for the right-hand part of the picture. On the left is a gap, about 1.95 seconds long, with no span at all. Our setup records no spans for database work, so a gap is all we can see of the wait for a connection. This order was lucky: it got one just before the two-second limit.

Put the two traces side by side and the story turns around. The failing orders have nothing to do with payments directly. They are waiting for connections, and the connections are held by *other* orders, which are waiting for payments. The database itself isn't slow at all. Once the payment had returned, this order needed only about three more milliseconds, including its last database update.

A little arithmetic confirms it. If ten connections are each held for three seconds, the service can finish 10 / 3 = 3.3 orders per second. That is exactly the rate of paid orders we measured. About nine arrive each second, so the rest queue up, and most of them give up.

Each signal did a different job here. Metrics gave us the start, the size, and the full pool. The log named the error. Only the traces showed where the time went.

## Stop the damage first

In a real incident, you would act before finishing this analysis. As soon as a trace shows three seconds inside the payment service, tell that team and send them the trace ID. If something had been deployed at 12:43, you would roll it back without waiting for proof. This is **mitigation**: ending the harm to customers. The **fix**, which removes the cause, can wait for daylight.

That order is common practice, and there is some evidence that it works. In one study of 152 high-severity incidents in Microsoft Teams, "nearly 80% of incidents were mitigated without a code or configuration fix," and rolling back alone ended 22.4% of them ([Ghosh et al., "How to Fight Production Incidents?", SoCC 2022](https://doi.org/10.1145/3542929.3563482)). It is a single large service, so don't expect the same percentages at your company.

In our run, payments recovered at 12:46:19 because we switched the fault off. The investigation above used stored data, and yours can too. Signals outlive the incident.

## The tempting fix

Now it is daylight. Let's try the obvious change after all, since the log practically begged for it. We repeated the slowdown for 60 seconds with a pool of 20 and again with 50:

```bash
POOL_SIZE=20 docker compose up -d order-service
```

| Pool size | Orders placed | Orders failed (503) | p95 | Most connections seen in use | Most seen waiting |
|---|---|---|---|---|---|
| 20 | 414 | 110 | 5.6 s | 20 | 18 |
| 50 | 518 | 0 | 3.2 s | 27 | 0 |

(p95 is estimated from histogram buckets, and pool values are read only every 15 seconds.)

Twenty connections were not enough. With fifty, the errors disappeared. Is the problem solved?

The errors are hidden, and the slowness remains. Every order still waits three seconds for its payment, and 27 connections sit idle in the hands of requests that are not using them. We have only moved the limit. If payments took six seconds, nine orders per second would want about 54 connections by the same arithmetic, and we would be back at 12:46. Meanwhile, the database has to keep a larger number of connections open, and it has limits of its own.

Kakao Pay, a Korean payment company, met the same temptation. After each deployment, one of its services had connection timeouts. The team raised the pool from 30 to 50, and it didn't help. HikariCP's metrics in Grafana then showed that connections were being held longer only right after a deployment. The cause was a JVM that had not warmed up yet, and running its busiest code at startup, before real traffic arrived, fixed it. One heading in the post, in our translation, is worth pinning above your desk: "A connection timeout may not be a connection problem" ([Eden, Kakao Pay, 2026](https://tech.kakaopay.com/post/jvm-warm-up/)).

## Who is holding the connections?

We said that some orders hold a connection while they wait for payments. Here is the code that does it:

```java
@Transactional
Order place(PlaceOrderRequest request) {
    ...
    insert(order);
    ...
    PaymentStatus payment = payments.charge(order);
    ...
    updateStatus(order.id(), status);
    ...
}
```

It looks innocent, and you have probably seen code like it. `@Transactional` takes a connection from the pool when the method starts and gives it back when the method ends. Between the two database statements is an HTTP call. While payments answer in a few milliseconds, nobody notices. When they take three seconds, the connection is held for three seconds too.

The fix in `patches/release-connection.patch` removes the annotation, along with its import:

```diff
@@ -27,7 +26,6 @@
         this.meters = meters;
     }
 
-    @Transactional
     Order place(PlaceOrderRequest request) {
         Order order = new Order(UUID.randomUUID().toString(), request.customerId(), request.item(),
                 request.quantity(), request.paymentMethod(), OrderStatus.PENDING);
```

Each statement now borrows a connection for itself and returns it at once. We ran the same slowdown with the original pool size of 10. All 519 orders succeeded, and no scrape found a single connection in use.

Be careful about what this solved. p95 was still 3.2 seconds, just as with the pool of 50, because payments were still slow. What changed is that slow payments no longer use up the database connections, whatever the pool size. Any other request that needs the database can have one.

There is a price, too. With the transaction, a failed payment call rolled the new order back. Without it, the order is already saved, so if the payment call fails or the process dies in between, the row stays `PENDING`. We made one payment fail each way to check: with the original code, looking up the order returned a 404, and with the patch it came back as `PENDING`. A real shop needs a job that finds such orders and asks the payment service what happened to them. For most services that is a fair trade, but it should be a decision and not a surprise.

The error handling needs a look as well. Without a transaction, an exhausted pool should surface as `CannotGetJdbcConnectionException`, so the handler that turns `CannotCreateTransactionException` into a 503 would have to cover that one too. We read this in Spring's source code and did not run it.

## How long should we wait?

One question is left. Why should an order wait three seconds, or thirty, for payments? We added a read timeout of one second to the patched service:

```yaml
spring:
  http:
    clients:
      read-timeout: 1s
```

With payments still taking three seconds, p95 dropped to 1.1 seconds and the pool stayed free. And all 526 orders failed with a 502.

So the timeout protected the *service*. It didn't save one order, and with payments this slow it turned slow successes into fast failures. It also leaves some doubt, because the payment service may finish charging after we have stopped listening. Those `PENDING` orders need checking. You still want a timeout, since without one a stuck dependency can tie up your request threads. Choose it from what payments normally need, with some room to spare. The orders themselves will only work again when payments do.

## Write it down

After an incident, spend half an hour on a short review. Ask what made the mistake easy and which signal was missing. Leave out who made it. Our own list has three entries:

- The payment service had no alert of its own. Its team should have heard before we did.
- We had no alert for slow orders, only for failed ones.
- The wait for a connection was a gap in the trace. A gap means "look here," and nothing had taught us that.

And after the next deployment, watch the dashboard for a few minutes. That is when a change like this one shows what it really does.

Here is our finished note. Copy its shape for your own team.

> **Orders failing, 2026-12-24**
>
> **Impact:** 957 orders were refused with a 503. Orders that succeeded while payments were slow took three seconds or more.
>
> **Timeline**
>
> - 12:43:21 Payments begin to take 3 seconds.
> - 12:43:36 All 10 database connections are in use; 18 requests wait.
> - 12:43:53 `OrdersErrorBudgetBurnFast` fires.
> - 12:46:07 `OrdersHighErrorRatio` fires: 38.69% of orders fail.
> - 12:46:19 Payments are healthy again.
>
> **Cause:** `place()` held a database connection during the payment call.
>
> **What ended it:** the payment service recovered.
>
> **What we changed:** no connection is held during the call; a read timeout; a job for orders left `PENDING` (to do).
>
> **What would have told us sooner?** An alert on slow payments.
