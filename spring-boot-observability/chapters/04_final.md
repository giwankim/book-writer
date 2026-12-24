# Chapter 4. What to Watch, and Why Averages Lie

One hundred requests reach a service. Ninety-five of them finish in 0.1 seconds. The other five take a full minute. The average response time is 3.095 seconds, and not one caller waited three seconds.

These numbers are made up to show the arithmetic; we borrowed them from [an article by Jongho Jeon](https://medium.com/jongho-developer/spring-boot-meaningful-percentile-api-latency-metrics-58d1a78d91fb) (2021). But look at what the average has done. It tells you that everybody had a slightly slow day. In truth, most people noticed nothing and five people gave up.

Chapter 3 left us with plenty of metrics and no idea which ones matter. Two questions will sort that out. How do we describe "how long orders take" without hiding those five people? And which few numbers deserve a place on a screen that somebody will look at every day?

## Percentiles describe someone

Take the same hundred requests and line them up from fastest to slowest. Now you can point at a position in the line. The request in the middle is the **median**, or p50: half of the requests were at least this fast. The 95th request is p95, and the 99th is p99.

In our example p50 is 0.1 seconds, p95 is 0.1 seconds, and p99 is 60 seconds. Each of these is a wait that somebody really had. Read together, they also tell a story: a typical request is fine, and something is badly wrong for a few.

Notice that p95 saw nothing. The slow requests start at position 96, one step past it. This is why dashboards usually draw several percentiles at once. The median shows the normal experience, p95 shows the edge of it, and p99 shows the rare slow cases. When all three rise, everything is slow. When only p99 rises, a small group is in trouble.

Is one slow request in a hundred worth worrying about? Consider a page that makes ten calls in parallel and has to wait for all of them. If each call has a 1% chance of being slow, and the calls don't affect each other, about 9.6% of pages will contain at least one slow call. With a hundred parallel calls it is 63%. The second figure comes from "The Tail at Scale" by Jeffrey Dean and Luiz André Barroso ([*Communications of the ACM*, 2013](https://doi.org/10.1145/2408776.2408794)). Both are arithmetic on an idealized system, not measurements, but the direction holds: the more calls a page depends on, the more often users meet your rare slow case.

None of this makes the average useless. In a calm service it sits close to the median. In one of our runs the raw counters held 367 orders and 4.84 seconds of total time, an average of about 13 milliseconds, while the median over the last five minutes was about 12. The two part ways when something goes wrong for only some of the callers, which is exactly when you are looking.

## Percentiles do not add up, but buckets do

The easy way to get a p95 would be to let each instance of the service calculate its own and export the result. Micrometer can do this. The property is called `percentiles`, and you should probably leave it alone.

Here is why. Suppose two instances run behind a load balancer. Instance A handled 900 orders, all in 100 milliseconds. Instance B is struggling: it handled 100 orders, and each took 2 seconds. A's p95 is 0.1 seconds and B's is 2 seconds. What is the p95 of the whole service?

The tempting move is to average the two and get 1.05 seconds. But one order in ten was slow, so the 95th percentile of all 1,000 orders falls among the slow ones, and the right answer is 2 seconds. Once each instance has boiled its requests down to a single number, the information you need is gone. The [Prometheus documentation](https://prometheus.io/docs/practices/histograms/) says that averaging quantiles, its word for percentiles, "yields statistically nonsensical values."

What can be added up? Counts. Suppose each instance reports how many orders finished within 500 milliseconds. A says 900, B says 0, and together that is 900 out of 1,000. No information is lost.

A **histogram** is this idea repeated for many limits. Each limit is called a **bucket**, and each bucket is a counter: requests that took at most 5 milliseconds, at most 10, and so on. In Prometheus the metric name ends in `_bucket`, and the limit is in a label called `le`, for "less than or equal to." One request therefore increases every bucket that is large enough to hold it.

Two settings in the order service's `application.yaml` control this:

```yaml
management:
  metrics:
    distribution:
      percentiles-histogram:
        "[http.server.requests]": true
      slo:
        "[http.server.requests]": 500ms
```

The first turns on histogram buckets for incoming HTTP requests. It is a map from meter name to value, so you have to name the meter (or write `all`). A plain `percentiles-histogram: true` stops the application from starting, as [one developer found out](https://stackoverflow.com/questions/78917650). The brackets and quotes keep the dots in `http.server.requests` as part of the name.

The second adds one more bucket at exactly 500 milliseconds. The name `slo` will make sense in Chapter 8. For now, think of it as asking for a precise line at a limit you care about.

With buckets in Prometheus, this query gives the p95 of orders:

```promql
histogram_quantile(0.95,
  sum by (le) (
    rate(http_server_requests_seconds_bucket{job="order-service",uri="/orders",method="POST"}[5m])))
```

Read it from the inside out. `rate()` turns each bucket counter into requests per second. `sum by (le)` adds the instances together and keeps one total per bucket. If you drop `le` here, there are no buckets left to work with. Then `histogram_quantile` finds the bucket that contains the 95th percentile and estimates a position inside it.

After a short run with healthy payments, the same query with three different percentiles gave us:

```text
p50   0.01204038539659306
p95   0.015575836463017445
p99   0.027900031565203078
```

So about 12, 16, and 28 milliseconds. Ignore the long tail of digits. Prometheus knows only which bucket a request landed in, and it assumes that requests are spread evenly between the bucket's two limits. A percentile from a histogram is an estimate.

The 500-millisecond question has an exact answer, because we asked for that bucket:

```promql
sum(rate(http_server_requests_seconds_bucket{job="order-service",uri="/orders",method="POST",le="0.5"}[5m]))
/
sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))
```

In our run the result was `1`: every order Prometheus counted in that window finished within half a second.

Buckets have a price. Every bucket is a time series of its own, and in our service one combination of route and status produced 70 of them. Turn histograms on for the few timers where slow cases matter, and leave the rest alone. Chapter 7 returns to what extra series cost.

## Start with what the user feels

Now to the second question. Which numbers belong on the screen?

People have been answering this for a while, and their answers are close to each other. The best-known list comes from Google's [*Site Reliability Engineering*](https://sre.google/sre-book/monitoring-distributed-systems/) (2016). Its **four golden signals** are latency, traffic, errors, and saturation. Saturation means how full something is.

Tom Wilkie's **RED** method takes the first three and applies them to a service: **rate**, **errors**, and **duration**. How many requests arrive per second, how many of them fail, and how long do they take? It is a good place to start because it describes the service the way its callers experience it. Nobody writes to support about your thread count. They write because orders fail or because the page hangs.

Spring Boot measures all three with a single timer, `http.server.requests`. You met it in Chapter 3 under its Prometheus name, `http_server_requests_seconds`. The rate comes from `_count`, the duration from `_bucket`, and errors from `_count` again, filtered by the `outcome` label:

```promql
sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
/
sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))
```

This is the **error ratio**: failed orders divided by all orders. A ratio is easier to judge than a count. Ten failures a minute could be a disaster or a rounding error, depending on whether twelve orders arrived or twelve thousand.

There are two choices hidden in that query. First, it selects only `POST /orders`. The health checks from Chapter 2 also pass through port 8080, and they nearly always succeed. Counting them would make the error ratio look better than what customers see.

Second, it filters on `outcome`, although the metric also has a label named `error`. When an exception handler turns an exception into a tidy 502 response, as ours does, the exception counts as dealt with. Our failed orders were recorded with `error="none"` and `exception="none"`. The status and the outcome still tell the truth: `502` and `SERVER_ERROR`.

Client errors, the 4xx responses, have their own outcome and are not counted here. If someone sends a malformed order, the service was right to refuse it.

## Then look at what the service leans on

RED tells you that orders are slow. It has no opinion about why. For that we turn to the things a service can run out of: connections, threads, memory.

Brendan Gregg's [USE method](https://www.brendangregg.com/usemethod.html) gives the rule in one sentence: "For every resource, check utilization, saturation, and errors." Utilization is how much of the resource is in use. Saturation is how much work is waiting because no more is available. RED and USE belong together. As Wilkie [puts it](https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/), "It's really just two different views on the same system."

For a typical Spring Boot service, the views map to metrics like this:

| View | Question | Metric in Prometheus |
|---|---|---|
| RED: rate | How many requests arrive? | `http_server_requests_seconds_count` |
| RED: errors | What share fails? | the same, by `outcome` |
| RED: duration | How slow are the slow ones? | `http_server_requests_seconds_bucket` |
| USE: database connections | How many are in use? Is anyone waiting? Did anyone give up? | `hikaricp_connections_active` and `_max`, `hikaricp_connections_pending`, `hikaricp_connections_timeout_total` |
| USE: request threads | How many are busy, out of how many? | `tomcat_threads_busy_threads`, `tomcat_threads_config_max_threads` |
| USE: memory | How full is the heap after cleaning up? | `jvm_memory_used_after_last_gc_bytes`, `jvm_memory_max_bytes` |
| USE: garbage collection | How much time goes into pauses? | `jvm_gc_pause_seconds_sum` |

The **connection pool** deserves the closest look. Opening a database connection is slow, so Spring Boot uses HikariCP to keep a set of them open and lend them out. Ours has ten. Every request that touches the database borrows one and gives it back.

`active` at 10 out of 10 means the pool is fully used. That alone can be fine. The number to respect is `pending`, the threads standing in line for a connection. While it stays at zero, the pool is keeping up. If it stays above zero, users are waiting. And if they wait too long, HikariCP gives up and `timeout_total` rises.

Tomcat's threads follow the same logic, since each request being handled normally occupies one. These metrics are off by default. We switched them on with `server.tomcat.mbeanregistry.enabled: true`.

Memory needs a little care. The heap of a healthy Java application fills up, gets cleaned by the garbage collector, and fills up again, so "heap used" is a sawtooth that alarms beginners for no reason. What remains right *after* a collection is more informative, because that is memory the application is still holding on to. A slow climb there, day after day, suggests a leak.

This last example also shows how quickly names age. Many tutorials use `jvm_memory_usage_after_gc` for this purpose. It still exists in Spring Boot 4.2.1, but its own help text now begins with `[DEPRECATED: see jvm.memory.used_after_last_gc]`. We use the replacement.

## Six panels, six questions

Now we can put this on one screen. Open Grafana at `localhost:3000` and choose the dashboard **Order Service**. To give it something to show, send about five orders per second for five minutes:

```bash
./scripts/load.sh 5 300
```

![The Order Service dashboard during steady, healthy traffic: six panels, each titled with a question, showing traffic, error ratio, latency, connection pool, JVM, and orders by result](example/captures/dashboard-normal.png)
Figure 1. The Order Service dashboard under steady, healthy traffic

Each panel has a question for a title. Grafana's [own guidance](https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/) is that "A dashboard should tell a story or answer a question," and writing the question down is a useful test. If you can't phrase one, the panel is probably decoration.

You have already met most of the queries:

- **Traffic: how many requests per second?** Request rate, one line per URI. A sudden drop is as interesting as a spike, since it can mean that callers no longer reach you.
- **Error ratio: what share of orders fails?** The query above, with one addition that we'll come to in a moment.
- **Latency: how long do orders take?** Three `histogram_quantile` queries, for p50, p95, and p99.
- **Connection pool: is anyone waiting for the database?** `hikaricp_connections_active`, `_pending`, and `_max`, each filtered by `job="order-service"`.
- **JVM: is memory or garbage collection in trouble?** Two shares, heap still in use after the last collection and time spent in pauses.
- **Orders by result: is the business working?** Paid and declined orders per second, from a counter we wrote ourselves. That is Chapter 7's subject.

The JVM panel is the only one with queries we haven't shown:

```promql
sum(jvm_memory_used_after_last_gc_bytes{job="order-service",area="heap"})
/
sum(jvm_memory_max_bytes{job="order-service",area="heap"} > 0)
```

```promql
sum(rate(jvm_gc_pause_seconds_sum{job="order-service"}[5m]))
```

The `> 0` drops memory pools that report -1 because they have no maximum of their own. The second query measures pause seconds per second, so a value of 0.02 means the application spent 2% of its time paused.

Try to read the screen in the order of your questions, too. Start with traffic, errors, and latency: are users all right? If they aren't, move on to the pool and the JVM and look for something that changed at the same moment. Starting from the resources is tempting, because there is always something odd to find down there, whether or not it hurts anyone.

You will want a seventh panel sooner or later, and then a twentieth. Resist for a while. Six panels fit on one screen, and you can take them in at a glance when you are tired and in a hurry.

### When "no errors" looks like "no data"

The first version of our dashboard had a fault. Everything was healthy, orders were flowing, and the error ratio panel showed two words: "No data."

Those words usually mean that something is broken, such as a typo or a missing metric. We ran the query by hand and Prometheus agreed with the panel. It returned nothing, although 367 orders had just succeeded.

What happened? A time series comes into existence when something is first recorded in it. No order had failed since the service last started, so it was reporting no series with `outcome="SERVER_ERROR"`. The top half of the division had nothing to add up, and in PromQL, nothing divided by something is nothing. We had expected zero.

The dashboard therefore uses this version:

```promql
(sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
  or vector(0))
/
sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))
```

`or vector(0)` means "if the left side is empty, use zero." Now a healthy service draws a flat line at 0%, and "No data" goes back to meaning that something deserves a look.

The same surprise waits in any query that filters for failures. This is a good reason to practice the habit from Chapter 3 with bad news as well as good: "Send one, see one" should cover failures too. A single failed order isn't enough here, because `rate()` has to see a counter grow between two scrapes. So make every payment fail, run a little load, and then return to normal:

```bash
./scripts/faults.sh 0 1 0
./scripts/load.sh 5 60
./scripts/faults.sh 0 0 0
```

The error ratio climbs, and it doesn't fall back the moment you repair the payments. The query looks at the last five minutes, so the failures need that long to leave the window.

You now have a screen that shows orders are failing, how many, and since when. It cannot show you which ones.
