# Chapter 3. Counting Things Over Time

```text
orders_processed_total{result="paid"} 367.0
```

Is that a lot of orders?

You cannot tell, and neither can we. It could be a quiet year or a busy minute. To judge the number, you have to know when the counting started and what the number was a little while ago. A single reading says almost nothing, but two readings with a known time between them tell you a speed.

Most of what we call metrics rests on this small idea. The application keeps simple counts. Something else reads them at regular intervals and remembers. A graph is what you get when you put the readings side by side.

Why go to the trouble? One developer describes a day when a report came in that an API had become slow. The error tracker was empty and the logs contained no exceptions. Only after logging in to the server and running `top` did they find the cause: the heap was more than 90% full, and the JVM was collecting garbage almost constantly ([Srue, 2026](https://www.srue.kr/blog/spring-boot-actuator-monitoring)). Nothing had failed, so nothing was reported. A number recorded over time would have shown the heap filling up.

## Three kinds of numbers

Our two services expose their numbers at `/actuator/prometheus`, on the management port from the last chapter. The library that does the measuring is **Micrometer**. Spring Boot uses it internally, and you use the same library for metrics of your own. **Prometheus** is the separate program that collects and stores the readings. Two dependencies in `order-service/build.gradle` matter here:

```groovy
implementation 'org.springframework.boot:spring-boot-starter-actuator'
runtimeOnly 'io.micrometer:micrometer-registry-prometheus'
```

The first brings Micrometer and the endpoints. The second teaches Micrometer to write its numbers in the text format that Prometheus reads. Here is a small part of that text:

```text
# TYPE orders_processed_total counter
orders_processed_total{result="paid"} 367.0

# TYPE hikaricp_connections_idle gauge
hikaricp_connections_idle{pool="HikariPool-1"} 10.0

http_server_requests_seconds_count{error="none",exception="none",method="POST",outcome="SUCCESS",status="201",uri="/orders"} 367
http_server_requests_seconds_sum{error="none",exception="none",method="POST",outcome="SUCCESS",status="201",uri="/orders"} 4.842174977
http_server_requests_seconds_max{error="none",exception="none",method="POST",outcome="SUCCESS",status="201",uri="/orders"} 0.114609375
```

You are looking at three kinds of metric. A **counter** only goes up, like the distance display in a car. A **gauge** goes up and down, like the speedometer; here it says that ten database connections are idle at the moment. A **timer** measures how long things take, and it arrives as several numbers: how many times something happened, how many seconds that took in total, and the longest recent one. Divide the sum by the count and you get an average of about 13 milliseconds per order. Chapter 4 will explain why that average deserves some suspicion.

### Names and labels

The part in curly braces is what makes metrics useful. Each `key="value"` pair is a **label**, and it lets you ask for a part of the whole: only `POST` requests, only status 201. Micrometer calls the same thing a *tag*. If you read "tag" in Java documentation and "label" in Prometheus documentation, they mean the same idea.

Every different combination of label values is stored as its own **time series**, a list of readings over time. When we asked our small order service for its metrics, it returned 291 of them. The number grows with every new label value, so labels need some restraint. Chapter 7 shows what happens without it.

Names also change on the way from Java to Prometheus. In Java, the request timer is called `http.server.requests`. Prometheus prefers underscores and wants the unit in the name, so it becomes `http_server_requests_seconds_count` and its siblings. Our counter, `orders.processed`, gets the ending `_total`. When a search for a metric finds nothing, try the other spelling first.

## Prometheus comes to you

How do the numbers get from the service to the store? You might expect the application to send them. Prometheus works the other way around: it visits each application and reads the page, just as you did with `curl`. One such visit is called a **scrape**. The file `observability/prometheus/prometheus.yml` tells it where to go:

```yaml
global:
  scrape_interval: 15s
  evaluation_interval: 15s

rule_files:
  - rules-*.yml

alerting:
  alertmanagers:
    - static_configs:
        - targets: ["alertmanager:9093"]

scrape_configs:
  - job_name: order-service
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["order-service:8081"]

  - job_name: payment-service
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["payment-service:8081"]
```

Start at the bottom. Each entry under `scrape_configs` is a *job*, a name for a group of instances that do the same work. `targets` lists their addresses. Inside the Compose network, containers reach each other by service name, so the address is `order-service:8081`, with the management port. `metrics_path` is needed because Prometheus would otherwise look at `/metrics`, and Spring Boot serves the page elsewhere. Prometheus adds the job name to everything it reads, as a label called `job`.

At the top, `scrape_interval` asks for a reading every 15 seconds. More often would show more detail and need more disk. The developer from the slow-service story tried 5 seconds, saw the disk fill quickly, and found 15 to be enough. The readings themselves are kept for 15 days unless you configure something else ([Prometheus documentation, "Storage"](https://prometheus.io/docs/prometheus/latest/storage/)). The `rule_files` and `alerting` sections, and the `evaluation_interval` that goes with them, are about alerts. They can wait until Chapter 8.

Pulling has a pleasant consequence. Since Prometheus knows whom it should visit, it also knows when nobody opens the door. For every target it records a metric of its own, called `up`: 1 if the last scrape worked, 0 if it did not. A service that pushes its numbers and then crashes merely goes silent. With `up`, the silence is itself a number.

### One setting that is easy to miss

The tracing starter in our example, `spring-boot-starter-opentelemetry`, also knows how to deliver metrics, and it does so by pushing. Unless you say otherwise, Spring Boot 4.2 sends them over a protocol called OTLP to a receiver it expects on the local machine. We already have a route for metrics, so the order service turns the second one off:

```yaml
management:
  otlp:
    metrics:
      export:
        enabled: false                # metrics are scraped, not pushed
```

Choose one route and stay with it, because the same metric has different names on each. By default the pushed request timer is counted in milliseconds, and its name says `_milliseconds_` where ours says `_seconds_`. A dashboard made for one route stays empty on the other. Every query in this book uses the scraped names.

## From a count to a speed

Now we can answer the opening question. Prometheus has its own page at `http://localhost:9090`, with a box for queries. The language is called **PromQL**, and you can go a long way with three pieces of it.

The first is the *selector*, a metric name with conditions on its labels:

```text
http_server_requests_seconds_count{job="order-service"}
```

This returns the current count for every matching time series. The second piece is `rate()`, which turns counts into a speed. It looks at the readings in a time window and calculates how fast the counter rose, per second:

```text
rate(http_server_requests_seconds_count{job="order-service"}[5m])
```

The `[5m]` is the window, the last five minutes. You still get one result per time series, split by status, method, and everything else. The third piece, `sum by`, adds the results together and keeps only the labels you name. We ran the full query after sending orders for 80 seconds:

```text
PromQL> sum by (uri) (rate(http_server_requests_seconds_count{job="order-service"}[5m]))
{"uri":"/livez"}  0.004468807991910302
{"uri":"/readyz"}  0.007017396124993859
{"uri":"/orders"}  1.7278745242790208
```

So the shop was handling about 1.7 orders per second, and a few health probes on the side. If you do the division yourself, 367 orders in 80 seconds is closer to 4.6 per second. Why the difference? The window is five minutes long, and our script filled only 80 seconds of it, so the quieter minutes pull the average down. Spread over five minutes, 367 orders alone would give about 1.2. Most of the rest comes from test orders we had placed earlier in the same window. The result is also an estimate, because `rate()` extends the readings it has to the edges of the window. A longer window gives a calmer line that reacts later, and a shorter one shows more of the bumps. Switch the page from table to graph, and there is your line.

### Why `rate()` comes before `sum()`

Counters live in the memory of the application, so a restart sets them back to zero. This happened in our run. The order service had started only two minutes before we read the 367, and the orders we had placed before the restart were not in the number. They still counted toward the 1.7.

That is because `rate()` is prepared for restarts. When a counter falls, it concludes that there was a restart and continues from the new value. It can only do that while it sees each counter separately.

Picture two instances, with counts of 10,000 and 8,000. The second one restarts. If you add them up first, the total drops from 18,000 to 10,000. That looks like a counter that was reset and then climbed to 10,000 at once, and your graph shows a huge burst of orders that never happened. Prometheus has a short rule for it: "always take a rate() first, then aggregate" ([Prometheus documentation, "Query functions"](https://prometheus.io/docs/prometheus/latest/querying/functions/#rate)). In practice, `rate()` goes on the inside and `sum()` on the outside.

## Send one, see one

There is an uncomfortable side to all this. When a feature of your application breaks, a test fails or a user complains. When your *measuring* breaks, nothing happens. The orders continue, the graph stays empty, and an empty graph looks a lot like a quiet day. You find out weeks later, in the middle of an incident, when you need the numbers.

These are three common ways to get there:

| What you see | A likely cause |
|---|---|
| `/actuator/prometheus` answers 404 | The Prometheus registry is not among the dependencies, or `prometheus` is missing from the exposure list |
| The application measures, but Prometheus has nothing | The metrics are pushed somewhere else, or the job has the wrong port or path |
| A dashboard copied from the internet says "No data" | It was built for metric names from another route or another version |

The first one has its own [Stack Overflow question](https://stackoverflow.com/questions/76941009). None of the three stops the application from serving customers, which is why they can last so long.

The remedy is a habit, and we will use it for the rest of the book under the name **Send one, see one**: after you add or change any instrumentation, send one request and look for its signal at the destination.

The word that matters is *destination*. Seeing the counter in the output of `curl` proves that the application counts. It does not prove that the reading arrives in Prometheus, and that is where you will look for it at three in the morning. For a metric, the whole exercise takes a minute:

1. Query the count in Prometheus and note the value: `http_server_requests_seconds_count{job="order-service",uri="/orders"}`.
2. Place one order with `curl`.
3. Wait for the next scrape, up to 15 seconds, and run the query again. It should be one higher.

If it is not, walk back along the route. Ask Prometheus for `up{job="order-service"}`. If it returns 0, Prometheus cannot read the page, so check that the service is running, then the port and the path. If it returns nothing at all, the job is missing from the configuration. If it returns 1, open `/actuator/prometheus` yourself and look for the name, letter by letter. At each step you learn on which side of it the signal was lost.

Logs and traces take other routes, but the habit is the same: one request, then a look at the far end. It is a good last step for any pull request that touches instrumentation.

If your project is on an older Spring Boot version, some starters and property names differ. Appendix B lists them.

## Plenty of numbers

You can now follow a number from a line in memory to a line on a graph. To watch another service, you add a job, check `up`, and send one request.

What you have at this point is plenty rather than clarity. A small service with two endpoints of its own gave us 291 time series, covering memory, threads, connections, and requests, and almost none of them needed a line of our own code. All of them could be graphed. Nothing so far tells us which handful would have shown that customers were unhappy on Sunday night.
