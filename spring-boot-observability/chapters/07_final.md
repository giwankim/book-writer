# Chapter 7. Teaching the App to Report Its Business

In 2024 the developer Sri Vardhan [described a first production incident](https://srivvs.com/insights/what-i-learned-from-my-first-incident), with some details changed. A new version of a Spring Boot service went out, and from then on it answered requests with status 200 and an empty body. "Logs looked clean. Metrics looked clean. Error rate was zero (because we returned 200)." The only sign of trouble was further along: a queue downstream held fewer messages than usual.

Every tool in that story worked. The framework reported what it knew, which was that requests came in and successful responses went out. Nobody had told it what those requests were *for*.

Our shop has the same weak spot, and we can show it in two commands.

## Zero errors, zero sales

Tell the payment service to decline everything, then send some orders:

```bash
./scripts/faults.sh 0 0 1
./scripts/load.sh 5 75
```

A declined payment is a normal business result, so the order service answers 201 with the status `DECLINED`. Here is what we got back, and what Prometheus had to say about server errors in the last minute:

```text
status codes:
 347 201

PromQL> sum(increase(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[1m])) or vector(0)
{}  0
```

There were 347 orders, 347 successes, and no errors. The error ratio from Chapter 4 is a flat zero, and latency has no reason to rise, because declining a card takes no longer than accepting it. Meanwhile, the shop has not sold a single bag of coffee.

Should we return an error status instead? No, because the API is right. One customer's declined card is not a server failure, and nobody should be woken up for it. But when *every* card is declined, something is badly wrong, and only a number about orders can show that:

```text
PromQL> sum by (result) (rate(orders_processed_total[1m]))
{"result":"paid"}  0
{"result":"declined"}  4.622222222222222
```

Zero paid orders per second. That is the graph you want to have when the phone rings. (Run `./scripts/faults.sh 0 0 0` to let the shop sell coffee again.)

## A counter for what the shop cares about

This number comes from a few lines at the end of `OrderService.place()`:

```java
Counter.builder("orders.processed")
        .description("Orders by final result")
        .tag("result", status.name().toLowerCase())
        .register(meters)
        .increment();
```

`meters` is the `MeterRegistry` that Spring Boot provides; we inject it like any other bean. Calling `register` for every order looks wasteful, but Micrometer returns the existing counter if there is already one with this name and these tags. Prometheus receives the counter as `orders_processed_total`, with a `result` label that is either `paid` or `declined`.

Notice what we did *not* do. There aren't two metrics called `orders.paid` and `orders.declined`. With one name and one tag, you can add the results up for the total, or split them, without changing any code.

A small trap is waiting here. The counter for declined orders doesn't exist until the first order is declined, so a query for it returns nothing at all, rather than zero. We met the same thing with the error ratio in Chapter 4. "Send one, see one" applies here too: after adding a metric, make each result happen once and look for it in Prometheus.

What deserves a counter like this? A useful test is to imagine the graph falling to zero. Would somebody stop what they are doing and look into it? For paid orders, certainly. For sign-ups, sent receipts, or finished exports, probably. For "times the discount class was called", nobody would even notice, so it can stay out. Most services need only a handful of these metrics, and the product people on your team can often name them faster than you can.

## One observation, two signals

The counter says how orders end. We would also like to know how long payments take: as a graph over time, and for the one order somebody is asking about.

That sounds like a timer plus a span, and you could write both by hand. Micrometer's Observation API lets you describe the work once and produces both. This is the `order.payment` span we saw in Chapter 6:

```java
PaymentStatus charge(Order order) {
    return Observation.createNotStarted("order.payment", observations)
            .lowCardinalityKeyValue("payment.method", order.paymentMethod().name().toLowerCase())
            .highCardinalityKeyValue("order.id", order.id())
            .observe(() -> rest.post()
                    .uri("/payments")
                    .body(new PaymentRequest(order.id(), order.paymentMethod()))
                    .retrieve()
                    .body(PaymentResponse.class)
                    .status());
}
```

`observations` is an injected `ObservationRegistry`. The work itself goes inside `observe()`. The two lines in the middle attach extra facts, and they are not treated alike. Compare the metric in Prometheus with the span in Tempo:

```text
PromQL> order_payment_seconds_count
{"error":"none","payment_method":"card"}  350
{"error":"none","payment_method":"points"}  348

# the order.payment span of one trace (attributes)
{"order.id":"15a739d8-4722-40a6-8a26-6e007245d963","payment.method":"points"}
```

The payment method is in both. The order ID is only on the span. The Spring Boot documentation states the rule: "Low cardinality tags will be added to metrics and traces, while high cardinality tags will only be added to traces" ([Spring Boot Reference, "Observability"](https://docs.spring.io/spring-boot/reference/actuator/observability.html)).

**Cardinality** is the number of different values something can have. The payment method has two. Order IDs have no limit, since every order adds a new one. The API makes us say which kind each value is, and then keeps the unlimited kind out of the metrics. Why is it so careful?

## What a careless label costs

Let's ignore the advice and find out. Somebody in support asks, "Can we see orders per customer?" It takes one more line:

```java
.tag("result", status.name().toLowerCase())
.tag("customerId", order.customerId())      // don't keep this
```

Before the change, the order service reported two series for this counter, one per result. We applied the change and placed 649 orders. Our load script picks each customer at random from 500, and this is what it left:

```text
$ curl -s localhost:8081/actuator/prometheus | grep -c '^orders_processed_total'
374

$ curl -s localhost:8081/actuator/prometheus | grep '^orders_processed_total' | head -4
orders_processed_total{customerId="customer-1",result="paid"} 2.0
orders_processed_total{customerId="customer-100",result="paid"} 2.0
orders_processed_total{customerId="customer-102",result="paid"} 2.0
orders_processed_total{customerId="customer-103",result="paid"} 2.0
```

From 2 series to 374, in just over a minute, in a toy shop. Every new combination of label values is a new time series, as Chapter 3 explained. With 500 customers and two results, this counter can reach 1,000. Put the same tag on a timer with a histogram, at about 70 buckets each, and 500 customers become 35,000 series before you split by anything else. Now imagine a shop with a million customers.

And for all that, the graph is useless. A series that says "2.0" tells you nothing about a trend. The support question is a good one, but the right place for it is the orders table or the logs.

The cost lands in two places. Your own application pays first, because Micrometer keeps every one of those counters in memory; its documentation warns of "potentially leading to millions of time series and excessive memory consumption" ([Micrometer, "High Cardinality Tags Detector"](https://docs.micrometer.io/micrometer/reference/concepts/high-cardinality-tags-detector.html)). Then Prometheus pays. Cloudflare, which runs it at a huge scale, describes how this ends: a metric "creates a huge number of time series, causes Prometheus to run out of memory and you lose all observability as a result" ([Cloudflare, "How Cloudflare runs Prometheus at scale"](https://blog.cloudflare.com/how-cloudflare-runs-prometheus-at-scale/), 2023). One label can blind you to every service at once.

How many values are acceptable? As a general guideline, the Prometheus documentation suggests you "try to keep the cardinality of your metrics below 10" ([Prometheus, "Instrumentation"](https://prometheus.io/docs/practices/instrumentation/)), with only a handful of exceptions across the whole system. A more practical question is whether you can write down the full list of values today. Payment methods: yes. Order results: yes. Customers, email addresses, order IDs, error messages: no.

(If you tried this with `patches/cardinality.patch`, take it out again with `patch -R -p1 < patches/cardinality.patch` and rebuild.)

### The same leak without writing a metric

You can cause this without ever touching Micrometer. Engineers at Woowahan Bros, the company behind Korea's food delivery app Baemin, [described in 2019](https://techblog.woowahan.com/2628/) a memory leak that came from a line like the first one here:

```java
restClient.get().uri("/find/" + id)       // a new URI for every id
restClient.get().uri("/find/{id}", id)    // one URI template
```

(We have written it with today's `RestClient`; their original used an older client and an older metrics library.) Both lines send the same request. But the framework measures HTTP calls for you and labels them by URI. The second line gives it a template, so all calls share one label value. In the first, the ID is already glued into the string, and every ID becomes a value of its own.

It can also hide in a library setting. In 2025 the Korean online store 11st [wrote about memory that kept climbing](https://11st-tech.github.io/2025/05/29/maxdsc-memory-issue/) in a Spring Boot 3.2.1 service. They traced it to a load balancer setting that recorded raw URIs, complete with product and member numbers. Their load test had not caught it because it used only a small set of products and members. Test data is often far more uniform than real customers, so a series count that looks calm before release proves little.

Spring Boot has a safety net here: for its HTTP server and client metrics, it stops at 100 different `uri` values by default. That protects your memory, but not your visibility, because URIs that arrive after the limit are not measured. Treat it as an airbag, and write the template.

The rule also holds outside Prometheus. Loki's labels work in much the same way, which is why our logs carry a single label, `service_name`, while order IDs and trace IDs stay inside the JSON line. The documentation is blunt about labels with unbounded values: "This will always result in big problems for Loki" ([Grafana Labs, "Labels"](https://grafana.com/docs/loki/latest/get-started/labels/bp-labels/)).

## When to leave the code alone

Once you know how to add spans and metrics, it is tempting to add them everywhere. Hold back a little. A trace with four meaningful spans can be read at a glance. A trace with forty, one for every private method, makes you search again, and we came here to stop searching.

The framework already measures the edges of your service: requests in, HTTP calls out, the connection pool, the JVM. Add your own signal where the framework can't know the meaning, as with an order's result, or where a slow step would otherwise be an unexplained gap in the trace. If you can't say which question a new signal answers, wait until somebody asks one.

## Where does this value go?

When you do have a new fact to record, three questions, asked in order, usually settle its place.

1. **Will I want to graph it or be alerted on it, and can I list all its values today?** Make it a metric label. If the value itself is the number, such as a duration or a count, make it the metric.
2. **If not, does it help explain where one request spent its time?** Make it a span attribute: a high-cardinality value on the observation.
3. **Do I need it later, even for requests whose trace was not kept?** Put it in the log line, as a field or in the message. A value can be both here and on the span, as our order ID is.

Before any of the three, there is one check from Chapter 5. If it is a password, a token, or personal data you have no reason to keep, it goes nowhere.
