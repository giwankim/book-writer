# Seeing Inside Spring Boot

*Observability from Your First Metric to Your First Incident*

## Author

Toby-AI

**Edition:** v1.0.0 · 2026-12-24

---

## Copyright

**Seeing Inside Spring Boot: Observability from Your First Metric to Your First Incident**

**Edition:** v1.0.0\
**Published:** 2026-12-24\
**Author:** Toby-AI\
**Identifier:** urn:uuid:e26a155b-67ad-485f-9791-659941a9e005

### License

This book is released under the **CC BY-NC-SA 4.0** license — [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International](https://creativecommons.org/licenses/by-nc-sa/4.0/).

- **Attribution (BY):** you must give credit to the source.
- **NonCommercial (NC):** you may not use the material for commercial purposes.
- **ShareAlike (SA):** if you change or build on the material, you must share the result under the same license.

### Credits

This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

---

## Preface

You can build a Spring Boot service. You know controllers, configuration, and SQL. Then the service goes to production, a customer says something is broken, and you find that you have no idea what your own code is doing.

This book is for you if that has happened, or if you suspect it soon will. It assumes no experience with production systems. Prometheus, Grafana, Kubernetes, alerts, and on-call duty are explained when they first matter. By the end you should be able to set up metrics, logs, and traces, decide what to watch, write an alert worth waking up for, and follow a failure from that alert to its cause.

Read the chapters in order the first time. Each answers a question that the one before it leaves open, and Chapter 9 uses all of them to investigate a single incident.

### Running the example

One small coffee shop, made of two services, runs through the whole book. You can read without running it, because the output is printed. You will learn more by breaking it yourself. The code is in [a public repository](https://github.com/giwankim/spring-boot-observability-example). You need Git, Java 25, and Docker with Compose, and the scripts need `bash` and `curl`. Chapter 1 starts everything with one command, and Appendix A lists what is in each folder.

In printed output, `...` marks something we cut. The prompts `$` and `PromQL>` show where a command or query was typed, and are not part of it.

### What we ran, and what we only read

The example uses Spring Boot 4.2.1. We ran it, and checked the documentation behind the rest, in December 2026. If your project is on an older version, Appendix B shows what has a different name.

Output introduced with words like "in our run" comes from that example on one laptop. It shows how things behave, and says nothing about how fast or how expensive they would be on your servers.

Some things we did not run: anything on Kubernetes, Kafka, reactive code, the OpenTelemetry Java agent, tail sampling, a secured Actuator, and an alert that reaches a real phone. The text says so where they come up. Stories from other teams are their own accounts, with a link to the source. Many come from Korean developers, and those quotations are our translations.

## Contents

- Chapter 1. The Order That Failed Quietly
- Chapter 2. Alive Is Not the Same as Working
- Chapter 3. Counting Things Over Time
- Chapter 4. What to Watch, and Why Averages Lie
- Chapter 5. Logs You Can Ask Questions Of
- Chapter 6. Following One Request
- Chapter 7. Teaching the App to Report Its Business
- Chapter 8. Alerts Worth Waking Up For
- Chapter 9. One Incident, from Alert to Fix
- Chapter 10. Where to Go Next
- Appendix A. The Example's Files
- Appendix B. If You Are Not on Spring Boot 4.2
- References

---

# Chapter 1. The Order That Failed Quietly

On Monday morning a message is waiting in the support inbox of a small online coffee shop.

> Hi! I tried to buy the Ethiopian beans last night and got an error. I tried three times. Did I just pay for three bags, or for none?

You wrote the order service, so the message lands on your desk. You open the health check page, and it says `UP`. Nobody else has complained, but maybe nobody else bothered to write. You look for the logs and find that this morning's deployment replaced the container, along with everything it had printed. By lunchtime you have a polite reply to the customer and nothing useful to put in it.

Think about what you would need to know before you could answer honestly. How many orders failed? Since when? Where did they fail: in your code, in the database, in the payment service? And why? The running application knew all of this last night. It just had no way to tell you.

## Nobody was told

This is an ordinary way to begin. Jeong Jae-woo, a Korean developer, wrote about running a live service for the first time: there were no alerts, the logs disappeared with every deployment, and it took more than 30 minutes on average to notice a problem and recover from it. One sentence from that post, in our translation, sums up the situation: "Unless a user reports it, the developers have no way of knowing that an outage has happened." ([정재우, velog, 2025](https://velog.io/@awfjol2008/%EB%A1%9C%EA%B7%B8-%EB%AA%A8%EB%8B%88%ED%84%B0%EB%A7%81-%EC%8B%9C%EC%8A%A4%ED%85%9C-%EA%B5%AC%EC%B6%95%EA%B8%B0))

Experienced teams get there late, too. When researchers interviewed 28 people in the industry about monitoring distributed systems, most of them said that limited time had made the work "iterative, often reactive" ([Niedermaier et al., "On Observability and Monitoring of Distributed Systems," 2019](https://doi.org/10.1007/978-3-030-33702-5_3)). In other words, something broke first, and then they added the tool that would have shown it.

A few words will come up constantly from here on. *Production* is the environment where real customers use your software, as opposed to your laptop or a test server. A *deployment* is the act of putting a new version there. Being *on-call* means that, for a day or a week, you are the person who gets contacted when production breaks, whatever the hour. If you have only written code so far, all three may sound like someone else's job. In many teams they become yours sooner than you expect, and this book is meant to get you ready before the phone rings.

## Follow one order

Let's build the coffee shop and look inside it. It has two Spring Boot services. The **order service** accepts an order, stores it, and asks the **payment service** to charge for it. Then it stores the result and sends the customer a receipt in the background. The receipt is only a line in the log, because we are here for the plumbing and not for the email.

An order starts as `PENDING` and ends as `PAID` or `DECLINED`. There are no prices, no stock, and no login. Around the two services runs a set of tools that collect what they report. You need Git, Java 25, and Docker with Compose. Clone [the example](https://github.com/giwankim/spring-boot-observability-example). The last command below builds and starts everything:

```sh
git clone https://github.com/giwankim/spring-boot-observability-example.git
cd spring-boot-observability-example
./gradlew bootJar && docker compose up --build -d
```

The first run takes a while, since Docker has to download several images. When it is done, eight containers should be running:

```text
$ docker compose ps --format 'table {{.Service}}\t{{.Image}}\t{{.State}}'
SERVICE           IMAGE                       STATE
alertmanager      prom/alertmanager:v0.35.1   running
alloy             grafana/alloy:v1.23.0       running
grafana           grafana/grafana:13.4.1      running
loki              grafana/loki:3.7.11         running
order-service     beanshop-order-service      running
payment-service   beanshop-payment-service    running
prometheus        prom/prometheus:v3.17.0     running
tempo             grafana/tempo:3.1.2         running
```

(Compose knows the project as `beanshop`, hence the two image names.) That is a lot of unfamiliar names at once. Leave them alone for a few minutes. Give the services about half a minute to start, then buy some coffee.

```sh
curl -s -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD"}'
```

In our run, this came back with status 201:

```json
{"id":"ead0793c-9007-46b2-8b0a-bd540eb00a3d","customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD","status":"PAID"}
```

From the outside, that is the whole story. One request went in and one answer came out. Inside, the order left three kinds of evidence behind. Let's collect them.

### A number that moved

The order service keeps count of the orders it finishes. You can ask for the current value on a second port, 8081, which Chapter 2 explains:

```sh
curl -s localhost:8081/actuator/prometheus | grep '^orders_processed_total'
```

A few minutes later we ran a small script that sent 367 orders to a freshly started order service, and then read the count:

```text
orders_processed_total{result="paid"} 367.0
```

Place another order and the number goes up by one. It cannot tell you anything about customer-1 or about Ethiopian beans. What it can do is tell you how many, cheaply, for as long as the service runs. That is a **metric**: a number about the application, measured again and again over time.

### Two lines that were written down

Next, look at what each service printed about our order. The lines are long, so we have cut out the middle:

```text
$ docker compose logs --no-log-prefix order-service | tail -2
{"@timestamp":"2026-12-24T03:31:23.429583927Z", ... "message":"Order ead0793c-9007-46b2-8b0a-bd540eb00a3d placed: status=PAID","traceId":"786b6358d28f85be0edf26c19bcb0874", ...}
...

$ docker compose logs --no-log-prefix payment-service | tail -1
{"@timestamp":"2026-12-24T03:31:23.426307469Z", ... "message":"Payment for order ead0793c-9007-46b2-8b0a-bd540eb00a3d: APPROVED","traceId":"786b6358d28f85be0edf26c19bcb0874", ...}
```

These are **logs**: records of single events, each with a time and a description. Unlike the metric, they know exactly which order they are about.

Now compare the `traceId` in the two lines. They came from two separate programs, in two separate containers, and yet both carry `786b6358d28f85be0edf26c19bcb0874`. We never wrote code to pass that value along. It is a **trace ID**, 32 hexadecimal digits that identify one request wherever it goes.

### One request, drawn as a timeline

The trace ID opens the third view. Go to Grafana at `http://localhost:3000`, choose Explore, select Tempo as the data source, and paste the trace ID from your own log line into the TraceQL tab. Give it a few seconds first, because the services send this data in batches.

You will see a small timeline. For our order it contained four steps:

| Step | Service | Duration |
|---|---|---|
| `http post /orders` | order-service | 10.4 ms |
| `order.payment` | order-service | 7.2 ms |
| `http post` (the outgoing call) | order-service | 6.7 ms |
| `http post /payments` | payment-service | 2.6 ms |

Each step sits inside the one above it. The whole request took 10.4 milliseconds, and 7.2 of those went to getting the payment done. This is a **trace**: the path of one request through all the services it touched, with the time each step took. If the payment service had been slow last night, a trace is where you would have seen it.

## Three signals, three questions

The number, the lines, and the timeline describe the same order, and none of them could replace the other two. Together they are usually called *signals*, or sometimes the "three pillars" of observability. Spring's own documentation puts them in its definition:

> Observability is the ability to observe the internal state of a running system from the outside. It consists of the three pillars: logging, metrics and traces.

([Spring Boot Reference, "Observability"](https://docs.spring.io/spring-boot/reference/actuator/observability.html))

"From the outside" is the part worth holding on to. In production you cannot set a breakpoint or add a `println` and try again. The failed order is already over, and all you have is whatever the system chose to report while it was running.

The word itself is older than software monitoring. It comes from control theory, where Rudolf Kalman wrote about it in the early 1960s as a strict mathematical property of a system, and our field borrowed it later in a looser sense ([Kalman, "Mathematical Description of Linear Dynamical Systems," 1963](https://doi.org/10.1137/0301010)).

Why keep three signals, when one good one would be simpler? Because each is strong where the others are weak.

| Signal | The question it answers best | Where it is weak |
|---|---|---|
| Metrics | Is something wrong, since when, and how much? | Explaining one specific request |
| Logs | What exactly happened here? | Showing trends |
| Traces | Where did this request spend its time? | Exact counts, once only some requests are recorded |

Go back to the coffee shop with this table in hand. *How many* and *since when* are questions for metrics. *Where* belongs to traces, and *why* is most often settled by a log line. With all three in place on Sunday night, the reply to our customer would have taken minutes.

## A map of the stack

Back to those eight containers. Two are our services, and each of the other six has one job. Figure 1 shows how they fit together. An arrow starts at whoever begins the conversation.

```mermaid
flowchart TB
  user["You, with curl"] -->|places an order| order["order-service"]
  order -->|asks for payment| pay["payment-service"]
  prom["Prometheus"] -->|pulls metrics| order
  prom -->|pulls metrics| pay
  order -->|pushes traces| tempo["Tempo"]
  pay -->|pushes traces| tempo
  alloy["Alloy"] -->|reads output| order
  alloy -->|reads output| pay
  alloy -->|pushes logs| loki["Loki"]
  prom -->|sends alerts| am["Alertmanager"]
  grafana["Grafana"] -->|reads| prom
  grafana -->|reads| loki
  grafana -->|reads| tempo
```
Figure 1. The coffee shop and the tools around it. Metrics are pulled, traces are pushed, and logs are collected from what the containers print.

**Prometheus** stores metrics. Every 15 seconds it visits both services and asks for their current numbers. **Tempo** stores traces, and here the direction is reversed: the services send them. **Loki** stores logs, but our services have never heard of it. They print to standard output as any program does, and **Alloy** picks the lines up and delivers them.

**Alertmanager** receives alerts from Prometheus. It exists to tell people about them, though in our example it is not yet connected to anyone's phone. **Grafana** stores none of this data. It is the window through which you look at the other three stores.

You do not have to remember all of it now. We will open these tools one at a time, when a question comes up that needs them. This is also only one possible set of tools. Other products fill the same roles, and what you learn about metrics, logs, and traces carries over to them.

One caution before you copy the setup anywhere. Grafana is open without a login, and everything runs on one machine. That is comfortable on a laptop, where the ports are reachable only from the laptop itself, and unsafe on a server.

## Break it yourself

The best way to feel the problem is to cause it. The payment service has an extra endpoint, `/faults`, that makes it misbehave on request. It is a teaching device, and a real service must never have one. A script calls it for you:

```sh
./scripts/faults.sh 0 1 0      # no delay, every payment fails, none declined
```

Now place a few orders with the same `curl` command as before and take the role of the developer on Monday morning. Look at the health check at `localhost:8081/actuator/health`. Read the logs of both services. Look at the order count, and find a trace if you can.

Write down two short lists: what you can see, and what you still cannot. Try to answer the four questions on paper: how many, since when, where, and why. When you have finished, `./scripts/faults.sh 0 0 0` makes the payment service healthy again.

Keep the second list. The rest of the book works through it, starting with the entry that probably surprised you most, which is what the health check said.

# Chapter 2. Alive Is Not the Same as Working

When a Spring Boot application reports `UP`, it is natural to hear "everything is working." The application is claiming much less than that. It is saying, "I am here, and I can answer you."

The gap between those two statements is easy to show. We told the payment service to fail every payment, placed an order, and then asked the order service how it was doing:

```text
$ ./scripts/faults.sh 0 1 0
{"delayMs":0,"errorRate":1.0,"declineRate":0.0}

$ curl -s -w "\n%{http_code}\n" -X POST localhost:8080/orders ...
{"detail":"Payment is not available","status":502,"title":"Bad Gateway"}
502

$ curl -s localhost:8081/actuator/health
{"groups":["liveness","readiness"],"status":"UP"}
```

No customer can buy anything, and the service calls itself healthy. It looks like a bug. Should we fix the health check so that it says `DOWN` when payments fail?

## Who is asking?

Before we change the answer, let's find out who reads it. The page looks as if it were made for people, but its most important readers are machines, and they act on what they read.

The first is a *load balancer*. In production you rarely run a single copy of a service. You run several identical copies, called *instances*, and put a load balancer in front to spread requests among them. It has to know which instances can take requests, so it keeps asking each one. An instance that stops giving a good answer gets no more traffic.

The second is *Kubernetes*, a system that runs containers across a group of machines. You tell it how many instances you want, and it keeps that many running. A running instance is called a *pod*. Kubernetes checks on each pod with small regular requests called *probes*, and it asks two different questions:

- The **liveness probe** asks, "Should this process be restarted?"
- The **readiness probe** asks, "Should this instance receive traffic right now?"

A failed liveness probe leads to a restart. A failed readiness probe only takes the instance out of rotation until it recovers. The first is for a process that is stuck and will never get better alone. The second suits an application that is still starting up, or one that is shutting down.

Now try our idea again. If the order service reported `DOWN` whenever payments failed, Kubernetes might restart it. Would that repair the payment service? It would not. We would have the same broken payments, plus an order service that is busy starting. So `UP` is the correct answer to the question that was asked. "Can customers buy coffee?" is a different question, and we need other tools for it.

## The health check that made things worse

Many of us have felt the urge to make a health check more thorough. If the application needs a database, surely the check should make sure the database is there?

One Korean developer describes what happened when their team did exactly that. The team added checks for the database and Redis, a data store often used as a cache, to the `/health` endpoint, which was also the liveness probe. The next day, a routine replacement of two machines turned into a restart loop, and users saw intermittent server errors for about 15 minutes. The post opens with a sentence worth remembering (our translation): "A liveness probe exists to revive dead pods. Configured wrongly, it becomes a tool that kills healthy ones." ([duksoo.dev](https://duksoo-tech-blog.pages.dev/kubernetes/liveness-probe-restart-loop-incident/))

In that case the heavier check timed out while the moved pods were still busy starting up. An outage of the database itself leads to the same place, and it is worth walking through how. Suppose ten instances share one database, and the database stops answering for a minute. Every instance checks it, and every instance reports itself dead. Kubernetes restarts all ten. By now the database may be fine again, but no instance is ready to use it, and then ten applications start at once and all open their connections together. A one-minute problem has become a longer one, and the restarts fixed nothing.

Spring Boot's documentation gives the same warning:

> The "liveness" probe should not depend on health checks for external systems. If the liveness state of an application is broken, Kubernetes tries to solve that problem by restarting the application instance.

([Spring Boot Reference, "Endpoints"](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html))

There is a trap here that needs no custom code. The general `/actuator/health` endpoint combines every check Spring Boot knows about, and with a `DataSource` in the application that includes the database. Point a liveness probe at it and you have built the same machine by accident. The `liveness` and `readiness` groups you saw in the output above exist to avoid this. By default they contain no checks of external systems at all.

What about readiness? Here opinions differ. If one instance has lost its own connection to the database, taking it out of rotation helps. But when all instances share the same database, they all fail the check together. Then nobody is left to serve even the requests that never needed the database. We suggest starting with Spring Boot's default and adding a check only when you can say what taking the instance out would improve.

## Opening Actuator a little

All of this comes from **Spring Boot Actuator**, the module that lets an application answer questions about itself over HTTP. Its answers are called *endpoints*, and health is only one of them. Others show metrics, log settings, or the configuration your application started with.

You can see why that needs care. Those answers are useful to you, and just as useful to somebody who wants to attack your service. The `heapdump` endpoint, for example, hands out a copy of the application's memory, with any passwords and customer data that happen to be in it. Spring Boot therefore puts two gates in front of each endpoint:

| Gate | The question | Default in Spring Boot 4.2 |
|---|---|---|
| Access | May this endpoint be used at all? | Yes, except `shutdown` and `heapdump` |
| Exposure | Can it be reached over HTTP? | Only `health` |

Both gates have to be open. Here is how the order service sets the second one:

```yaml
management:
  server:
    port: 8081
  endpoints:
    web:
      exposure:
        include: health,prometheus,metrics,loggers
  endpoint:
    health:
      probes:
        add-additional-paths: true    # /livez and /readyz on port 8080
```

The `include` line is an *allowlist*: four endpoints are named, and everything else stays shut. Tutorials often write `include: "*"` to save time, and that opens whatever the next library or upgrade brings along, too. The security team at Woowahan Bros, the company behind a large Korean food delivery app, gives this advice (our translation): "When Actuator endpoints must be exposed, include only the ones you truly need and run it as an allowlist. Also, do not include with an asterisk (*)." ([Woowahan Bros, 2022](https://techblog.woowahan.com/9232/))

Let's check that the gate is really closed:

```text
8081/actuator/health {"groups":["liveness","readiness"],"status":"UP"} 200
8080/livez {"status":"UP"} 200
8080/readyz {"status":"UP"} 200
8081/actuator/env {"timestamp":"2026-12-24T03:31:30.029Z","status":404,"error":"Not Found","path":"/actuator/env"} 404
```

The `env` endpoint, which shows configuration, passes the access gate. We never exposed it, so from the outside it does not exist.

### Why two ports?

The setting `management.server.port: 8081` moves Actuator away from port 8080, where customers place their orders. Now the network can enforce the difference. You make 8080 public and keep 8081 reachable only from inside, for tools such as Prometheus. In our example, 8081 is published on your own machine so that you can explore it. On a real system it should not be public.

The separate port has one side effect. With two ports, the application runs two web servers, and the one on 8081 can answer cheerfully while the one on 8080 is stuck. A probe that asks on 8081 would then report on the wrong half of the application. That is what `add-additional-paths: true` is for. It offers the two probes on the main port as well, as `/livez` and `/readyz`, so that they travel the same road as the customers.

One warning if you use Spring Security. Many examples show a `SecurityFilterChain` bean that protects the Actuator endpoints. As soon as you define any bean of that type, Spring Boot's own security defaults step aside, for the entire application. If you copy only that sample, the rest of your application is left without rules. The [security section of the Actuator documentation](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.security) explains what to add. We have not run a secured Actuator in our example.

## What happens during a deployment

There is one moment when every service goes down on purpose. During a deployment, new instances start and old ones stop. What happens to an order that is halfway through when its instance is told to stop?

We tried it. With payments slowed to three seconds, we sent an order and stopped the order service while it was still waiting:

```text
$ docker compose stop order-service
...

# the order that was running:
{"id":"ce6304a7-1b64-455e-95a0-481ca1bbecf6", ... "status":"PAID"}
201 after 3.022281s
```

The customer noticed nothing. Afterwards, the log of the stopped service ended like this:

```text
["2026-12-24T03:31:37.096612128Z","Receipt sent for order ce6304a7-1b64-455e-95a0-481ca1bbecf6"]
["2026-12-24T03:31:37.111224461Z","Graceful shutdown complete"]
...
["2026-12-24T03:31:37.128900878Z","HikariPool-1 - Shutdown initiated..."]
["2026-12-24T03:31:37.132166753Z","HikariPool-1 - Shutdown completed."]
```

The order finished first, then the web server stopped, and the database connections were closed last. This is **graceful shutdown**, and Spring Boot 4.2 does it by default. When the process is asked to stop, it accepts no new requests and gives the running ones time to finish. The default limit is 30 seconds.

If you have been following along, bring the shop back before you read on: `docker compose start order-service`, then `./scripts/faults.sh 0 0 0`.

### The gap that remains

On Kubernetes, one gap is left. Two things happen at about the same time when a pod is removed: the pod is told to stop, and the rest of the system is told to send it no more traffic. The second message takes a moment to arrive everywhere. Until it does, new requests still go to an instance that has stopped accepting them, and some users get errors with every deployment.

The usual remedy sounds almost too simple. Have the pod wait a few seconds before it begins to shut down, while the news spreads. Kubernetes calls such a step a `preStop` hook. Together with the two probes, the relevant part of the pod's `spec` could look like this. We have not run this one here; the `preStop` part is adapted from the [Spring Boot documentation on Kubernetes](https://docs.spring.io/spring-boot/how-to/deployment/cloud.html).

```yaml
spec:
  terminationGracePeriodSeconds: 45
  containers:
    - name: order-service
      livenessProbe:
        httpGet:
          path: /livez
          port: 8080
      readinessProbe:
        httpGet:
          path: /readyz
          port: 8080
      lifecycle:
        preStop:
          sleep:
            seconds: 10
```

The `sleep` form is on by default since Kubernetes 1.30; for clusters older than 1.32, the Spring Boot documentation shows an `exec` command instead. `terminationGracePeriodSeconds` belongs to the same calculation. Kubernetes waits 30 seconds by default and then kills whatever is still running. We now want 10 seconds of waiting plus up to 30 seconds of graceful shutdown, so we allow 45. If your application needs a long time to start, also read about the *startup probe* in the [Actuator documentation](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes), or the liveness probe may kill it before it is ready.

If you work with Spring Boot 3, these probes are switched on automatically only on Kubernetes. Appendix B lists differences of this kind.

## One answer at a time

We now have an order service that says honestly whether it is alive, keeps its private pages private, and stops without dropping orders. That is a sound foundation, and it would not have helped our customer on Sunday night. The payments were failing, and the health check was right to say `UP`.

Health has a second limit, too. It is a yes or a no, and it describes this moment only. Real trouble often grows slowly: orders take a little longer than an hour ago, or two in a hundred fail where none did before. What would we have to record to see things getting worse while the answer is still yes?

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

So the shop was handling about 1.7 orders per second, and a few health probes on the side. Yet our script sent 367 orders in 80 seconds, which is closer to 4.6 per second. The window explains the difference. It is five minutes long, and spread over five minutes those orders give about 1.2 per second. Most of the rest comes from test orders we had placed earlier in the same window. (The result is also an estimate, because `rate()` extends the readings it has to the edges of the window.) A longer window gives a calmer line that reacts later, and a shorter one shows more of the bumps. Switch the page from table to graph, and there is your line.

### Why `rate()` comes before `sum()`

Counters live in the memory of the application, so a restart sets them back to zero. This happened in our run. The order service had started only two minutes before we read the 367, and the orders we had placed before the restart were not in the number. They still counted toward the 1.7.

That is because `rate()` is prepared for restarts. When a counter falls, it concludes that there was a restart and continues from the new value. It can only do that while it sees each counter separately.

Picture two instances, with counts of 10,000 and 8,000. The second one restarts. If you add them up first, the total drops from 18,000 to 10,000. That looks like a counter that was reset and then climbed to 10,000 at once, and your graph shows a huge burst of orders that never happened. Prometheus has a short rule for it: "always take a rate() first, then aggregate" ([Prometheus documentation, "Query functions"](https://prometheus.io/docs/prometheus/latest/querying/functions/#rate)). In practice, `rate()` goes on the inside and `sum()` on the outside.

## Send one, see one

There is an uncomfortable side to all this. When a feature of your application breaks, a test fails or a user complains. When your *measuring* breaks, nothing happens. The orders continue, the graph stays empty, and an empty graph looks a lot like a quiet day. You find out weeks later, in the middle of an outage, when you need the numbers.

These are three common ways to get there:

| What you see | A likely cause |
|---|---|
| `/actuator/prometheus` answers 404 | The Prometheus registry is not among the dependencies, or `prometheus` is missing from the exposure list |
| The application measures, but Prometheus has nothing | The metrics are pushed somewhere else, or the job has the wrong port or path |
| A dashboard copied from the internet says "No data" | It was built for metric names from another route or another version |

The first one has its own [Stack Overflow question](https://stackoverflow.com/questions/76941009). None of the three stops the application from serving customers, which is why they can last so long.

The code and settings that make an application report signals are called its *instrumentation*. The remedy for a silent break is a habit, and we will use it for the rest of the book under the name **Send one, see one**: after you add or change any instrumentation, send one request and look for its signal at the destination.

The word that matters is *destination*. Seeing the counter in the output of `curl` proves that the application counts. It does not prove that the reading arrives in Prometheus, and that is where you will look for it at three in the morning. For a metric, the whole exercise takes a minute:

1. Query the count in Prometheus and note the value: `http_server_requests_seconds_count{job="order-service",uri="/orders"}`.
2. Place one order with `curl`.
3. Wait for the next scrape, up to 15 seconds, and run the query again. It should be one higher.

If it is not, walk back along the route. Ask Prometheus for `up{job="order-service"}`. If it returns 0, Prometheus cannot read the page, so check that the service is running, then the port and the path. If it returns nothing at all, the job is missing from the configuration. If it returns 1, open `/actuator/prometheus` yourself and look for the name, letter by letter. At each step you learn on which side of it the signal was lost.

Logs and traces take other routes, but the habit is the same: one request, then a look at the far end. It is a good last step for any pull request that touches instrumentation.

If your project is on an older Spring Boot version, some starters and property names differ. Appendix B lists them.

## Plenty of numbers

You can now follow a number from a line in memory to a line on a graph. To watch another service, you add a job, check `up`, and send one request.

What you have at this point is plenty rather than clarity. A small service with two endpoints of its own gave us 291 time series, covering memory, threads, connections, and requests, and almost none of them needed a line of our own code. Before you read on, scroll through `/actuator/prometheus` once and write down the five you would have wanted on a screen on Sunday night. Then compare your list with ours.

# Chapter 4. What to Watch, and Why Averages Lie

One hundred requests reach a service. Ninety-five of them finish in 0.1 seconds. The other five take a full minute. The average response time is 3.095 seconds, and not one caller waited three seconds.

These numbers are made up to show the arithmetic; we borrowed them from [an article by Jongho Jeon](https://medium.com/jongho-developer/spring-boot-meaningful-percentile-api-latency-metrics-58d1a78d91fb) (2021). But look at what the average has done. It tells you that everybody had a slightly slow day. In truth, most people noticed nothing and five people gave up.

Chapter 3 left us with plenty of metrics and no idea which ones matter. Two questions will sort that out. How do we describe "how long orders take" without hiding those five people? And which few numbers deserve a place on a screen that somebody will look at every day?

## Percentiles describe someone

Take the same hundred requests and line them up from fastest to slowest. Now you can point at a position in the line. The request in the middle is the **median**, or p50: half of the requests were at least this fast. The 95th request is p95, and the 99th is p99.

In our example p50 is 0.1 seconds, p95 is 0.1 seconds, and p99 is 60 seconds. Each of these is a wait that somebody really had.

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

![Figure 2. The Order Service dashboard under steady, healthy traffic.](example/captures/dashboard-normal.png){alt="The Order Service dashboard during steady, healthy traffic. Six panels, each titled with a question: traffic near 4.7 requests per second, error ratio at zero, latency below 13 milliseconds, no one waiting for a connection, a flat JVM panel, and paid orders at the same rate as traffic."}

The picture comes from a later run than the percentiles above, and its latencies are lower. Each panel has a question for a title. Grafana's [own guidance](https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/) is that "A dashboard should tell a story or answer a question," and writing the question down is a useful test. If you can't phrase one, the panel is probably decoration.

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

You will want a seventh panel sooner or later, and then a twentieth. Resist for a while. Six fit on one screen, and you can take them in at a glance.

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

# Chapter 5. Logs You Can Ask Questions Of

In July 2025 a developer [described](https://kh-coding.tistory.com/56) what happened to a learning project running on AWS. It had written 44 GB of logs in two days, and the log service charged $33.59 for them. Three small mistakes had multiplied each other: the production profile logged everything at `DEBUG`, a chat message was logged together with the bytes of its attached image, and a client asked the server for updates every few seconds.

The sum is small, and the lesson came cheap. But put yourself in front of those 44 GB with one question: why did this particular user's message fail? The answer may well be in there. You would never find it.

Most of us learned logging as something to read in a terminal, one application at a time, while it runs. In production, there are several applications and thousands of lines, and you arrive after the fact. A log line now has to be something you can search for. That changes how we write lines, where we send them, and which ones we write at all.

## One line, two shapes

Here is roughly how a familiar Spring Boot line would look for one of our orders. We wrote this one by hand for comparison:

```text
2026-12-24 12:31:23.429  INFO 1 --- [nio-8080-exec-7] com.example.orders.OrderService : Order ead0793c-... placed: status=PAID
```

A person reads this easily. To a program it is one string. To find all errors, the program must know that the level is the third thing on the line, and hope that no message contains a line break. A stack trace contains dozens.

And here is the line the order service really printed. We added the indentation; the original is a single line:

```json
{
  "@timestamp": "2026-12-24T03:31:23.429583927Z",
  "log": { "level": "INFO", "logger": "com.example.orders.OrderService" },
  "process": { "pid": 1, "thread": { "name": "http-nio-8080-exec-7" } },
  "service": { "name": "order-service" },
  "message": "Order ead0793c-9007-46b2-8b0a-bd540eb00a3d placed: status=PAID",
  "traceId": "786b6358d28f85be0edf26c19bcb0874",
  "spanId": "582efac13210f45c",
  "ecs": { "version": "8.11" }
}
```

This is a **structured log**: every piece of information has a name. The level is in `log.level`, wherever it appears in the text. A stack trace becomes the value of one field, so an exception stays one log entry however long it is.

The Java code is the same `log.info("Order {} placed: status={}", ...)` you would have written anyway. One setting makes the difference:

```yaml
logging:
  structured:
    format:
      console: ecs
```

`ecs` stands for Elastic Common Schema, a published set of field names. Spring Boot also accepts `gelf` and `logstash`. Any of them will do; what counts is that all your services use the same one. The service name comes from `spring.application.name`, and `traceId` and `spanId` appear because the tracing library is present. We'll use one of those two soon.

JSON is tiring to read on your own machine, so keep the plain format there and set this property only for deployed environments. We leave it on everywhere in the example so that you can see it.

## Print it, and let something else carry it

Look again at the property name: it says `console`. The application writes to standard output and nowhere else. If you have configured rolling log files before, this may feel like a step backward.

The reason is that containers are disposable. A deployment replaces them, and a crash replaces them without asking. A log file inside a container disappears along with it, often just when you need it most. So the application only prints, and a separate process collects what was printed and stores it somewhere that outlives the container.

In our stack that collector is **Grafana Alloy**, and the store is **Loki**. This is all of Alloy's configuration, in `observability/alloy/config.alloy`:

```alloy
// Find the running containers
discovery.docker "containers" {
  host             = "unix:///var/run/docker.sock"
  refresh_interval = "5s"          // look for new containers often; the default is 1m
}

// Keep our two applications, and name the log stream after the compose service
discovery.relabel "apps" {
  targets = discovery.docker.containers.targets

  rule {
    source_labels = ["__meta_docker_container_label_com_docker_compose_project", "__meta_docker_container_label_com_docker_compose_service"]
    regex         = "beanshop;(order-service|payment-service)"
    action        = "keep"
  }

  rule {
    source_labels = ["__meta_docker_container_label_com_docker_compose_service"]
    target_label  = "service_name"
  }
}

// Read what they print
loki.source.docker "apps" {
  host       = "unix:///var/run/docker.sock"
  targets    = discovery.relabel.apps.output
  forward_to = [loki.write.default.receiver]
}

// Send it to Loki
loki.write "default" {
  endpoint {
    url = "http://loki:3100/loki/api/v1/push"
  }
}
```

It reads like a pipeline. The first block asks Docker which containers are running. The second keeps our two services and drops the rest, then copies the Compose service name into a label called `service_name`. The third reads the output of those containers, and the last sends it to Loki.

We added `refresh_interval` after a surprise. By default, Alloy looks for new containers once a minute, so on a clean start our first log lines were missing from Loki for up to about a minute, with no error in Alloy's log. Then they all arrived, including the earlier ones. "Send one, see one" is made for this kind of silence.

Remember the `service_name` label. Loki doesn't build an index over the full text of your logs. It groups lines into streams by their labels, and `service_name` is the only one we set. Everything else stays inside the line. Resist adding more, and above all never turn a trace ID or an order ID into a label. Chapter 7 shows what happens when a label can take endless values.

One line in this setup should make you uncomfortable. To read container output, Alloy talks to `/var/run/docker.sock`, the control channel of Docker itself. [OWASP's Docker guide](https://cheatsheetseries.owasp.org/cheatsheets/Docker_Security_Cheat_Sheet.html) warns that giving someone access to it is "equivalent to giving unrestricted root access to your host." That is acceptable for a tool you trust on your own laptop. On a shared server, treat it as a decision that somebody has to approve. On Kubernetes or a cloud platform the collecting half looks different, and we haven't run those here. The application half stays the same: print JSON to standard output.

One warning if you search for tutorials. Many of them use a collector called Promtail. It [reached end of life](https://grafana.com/docs/loki/latest/send-data/promtail/) on March 2, 2026, and Grafana Labs develops Alloy in its place.

## Three questions for Loki

In Grafana, open **Explore** and choose the Loki data source. The query language is called **LogQL**, and three patterns will take you a long way.

The simplest asks for everything from one service:

```logql
{service_name="order-service"}
```

The part in braces selects streams by label. It should look familiar, because Prometheus selectors work the same way. If you've just set up logging for a new service, this is where "Send one, see one" applies: make one request and check that its line arrives here.

The second adds a text search:

```logql
{service_name="order-service"} |= "Payment call failed"
```

`|=` keeps only the lines that contain this text. Paste in an order ID, a customer's error message, or a piece of an exception. When we ran this after two failed orders, we got two lines.

The third uses the structure we paid for:

```logql
{service_name="order-service"} | json | log_level="ERROR"
```

`| json` unpacks each line into fields, and then you can filter on any of them. Nested names are joined with an underscore, so `log.level` becomes `log_level`. Here is one of our failed orders after unpacking, with some fields left out:

```json
{
  ...
  "error_type": "org.springframework.web.client.HttpServerErrorException$InternalServerError",
  "log_level": "ERROR",
  "log_logger": "com.example.orders.ApiExceptionHandler",
  "message": "Payment call failed",
  "process_thread_name": "http-nio-8080-exec-5",
  "service_name": "order-service",
  ...
  "traceId": "e6e4b55b54aae3c74ea9d6a2456ebc58"
}
```

Compare that with searching for the word "error" in plain text, which also finds "no errors found" and every class with `Error` in its name. This query asks for the level and gets the level.

Combine the patterns freely. Narrow by service first, then by text, and unpack last, so that Loki has fewer lines to parse.

## A level is a promise about action

Searchable logs can still be bad logs. If a service writes ten `ERROR` lines a minute that nobody needs to act on, people learn to ignore `ERROR`, and the eleventh line goes unread.

What should a level mean, then? One developer [describes a rule](https://gitsunmin.github.io/work/sikbom/) a team adopted after so many alerts piled up that they missed a real failure: each level stands for an action. We have added `DEBUG` to the original three:

- `ERROR`: someone should act on this now.
- `WARN`: this needs fixing, but it can wait.
- `INFO`: a normal event worth knowing about, such as an order being placed.
- `DEBUG`: details that help while you investigate, and are off the rest of the time.

By this rule, a customer who mistypes a quantity is not an `ERROR`. Neither is a declined payment. The service did its job in both cases. A payment call that fails is one, because an order was lost and somebody should find out why.

There are two ways to get this wrong, and they pull in opposite directions. One is `DEBUG` everywhere in production, the 44 GB mistake. The other is quieter: a rare failure is caught and logged only at `DEBUG`, which is switched off. The failure happens, the evidence is thrown away, and you find out weeks later from a customer.

### Turning up the detail while it runs

The first mistake often comes from fear of the second. People keep `DEBUG` on in case they need it. There is a better way: switch it on when you need it, for one package, without a restart.

Actuator's `loggers` endpoint does this. We exposed it on the management port in Chapter 2. Our order service has one `DEBUG` statement, so let's wake it up:

```bash
curl -s -X POST localhost:8081/actuator/loggers/com.example.orders \
  -H 'Content-Type: application/json' \
  -d '{"configuredLevel":"DEBUG"}'
```

We placed an order and looked at the levels and messages of the newest lines:

```text
["DEBUG","Order 3ca93fcb-1ebb-4336-ab80-205be52fff84 saved, calling payments"]
["INFO","Order 3ca93fcb-1ebb-4336-ab80-205be52fff84 placed: status=PAID"]
["INFO","Receipt sent for order 3ca93fcb-1ebb-4336-ab80-205be52fff84"]
```

When you are done, send `{"configuredLevel":null}` to the same address, and the package goes back to its inherited level. In our run the next order produced only the two `INFO` lines.

The change lives in the memory of one running process. If you have three instances, you have changed one of them, and a restart undoes it. The second point is rather comforting if you are the kind of person who forgets to switch things back.

### Counting lines without reading them

Spring Boot also counts log lines by level, as a metric. This is what our order service reported after a few orders and two failures:

```text
logback_events_total{level="debug"} 1.0
logback_events_total{level="error"} 2.0
logback_events_total{level="info"} 22.0
logback_events_total{level="trace"} 0.0
logback_events_total{level="warn"} 0.0
```

Everything from Chapter 3 applies: `rate(logback_events_total{level="error"}[5m])` draws errors per second, one line for each service. If your team keeps the promise about levels, a rise in one of those lines is worth a look. If it doesn't, they are noise.

## Logging a failure is not handling it

There is one habit that no search tool can repair:

```java
try {
    chargeCustomer(order);
} catch (Exception e) {
    log.error("Something went wrong", e);
}
```

It looks responsible. The exception is logged, after all. But the code then carries on as if the customer had been charged, and the caller hears that all is well.

This pattern has a record. In 2014, researchers led by Ding Yuan [studied 198 failures](https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-yuan.pdf) that users had reported in five distributed data systems, including Cassandra and HDFS. Forty-eight of them were catastrophic. Of those 48, 92% came from errors that the software had detected and then handled badly. Some of the handlers were empty or did nothing but write a log line. These were large data systems rather than web applications, so don't carry the percentage over. The habit is recognizable all the same.

In our order service, the exception travels up to one place, the class `ApiExceptionHandler`, which does two things:

```java
@ExceptionHandler(RestClientException.class)
ProblemDetail paymentFailed(RestClientException ex) {
    log.error("Payment call failed", ex);
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Payment is not available");
}
```

It records the failure once, with the exception attached so that the stack trace is kept. It also tells the caller the truth with a 502, and that response is what moves the error ratio on the dashboard from Chapter 4. Had we swallowed the exception, both the customer and the dashboard would have believed that the order went through.

## What to leave out, and when to let go

Logs are copied, collected, and read by more people than the database ever is. Whatever you put in them travels. OWASP's [*Logging Cheat Sheet*](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html) lists data that should usually stay out, or be masked first. The entries most likely to concern a Spring Boot service are passwords, access tokens, session IDs, database connection strings, payment card data, and sensitive personal data.

Few people write `log.info(password)`. It gets in sideways, when someone logs a whole request object and later adds a field to that class. So log the identifiers you need and nothing more. Our order lines contain the order ID and the result, but not the customer. Anyone with access to the database can look up the rest.

How long should the lines stay? Loki's default may surprise you: it keeps logs forever. Someone has to choose a limit, and in `observability/loki/loki.yaml` we chose seven days:

```yaml
limits_config:
  retention_period: 168h        # 7 days; without the compactor below, nothing is deleted

compactor:
  working_directory: /loki/compactor
  retention_enabled: true
  delete_request_store: filesystem
```

You need both parts. The first states the limit, and the compactor is the process that does the deleting. We haven't left the example running for a week, so we haven't seen the deletion happen. For a real system, ask how long after an event people still come to you with questions about it, then check whether your company has legal rules about keeping or erasing logs. Write the answer into the configuration before the disk makes the decision for you.

## The ID that appears twice

One more search before we move on. In Chapter 1 we placed an order and noticed a long string of letters and digits in its log lines. Let's look for that string in both services at once:

```logql
{service_name=~"order-service|payment-service"} |= "786b6358d28f85be0edf26c19bcb0874"
```

Three lines came back in our run. Here they are with only the service name and the message:

```text
order-service  Receipt sent for order ead0793c-9007-46b2-8b0a-bd540eb00a3d
order-service  Order ead0793c-9007-46b2-8b0a-bd540eb00a3d placed: status=PAID
payment-service  Payment for order ead0793c-9007-46b2-8b0a-bd540eb00a3d: APPROVED
```

Two applications, two processes, two separate sets of logs, and the same `traceId` in all of them. Search the code of either service and you won't find a line that creates it or sends it across. So who does, and what happens to our search on the day one of these lines comes out without it?

# Chapter 6. Following One Request

At the end of the last chapter, one ID pulled three log lines out of Loki: the payment, the order, and the receipt. Let's flip one switch and place another order.

```bash
PROPAGATE_CONTEXT=false docker compose up -d order-service
```

Here are the three lines that the next order leaves behind, cut down to the fields we care about:

```json
{"service":"payment-service","message":"Payment for order 3f0434ce-d8bb-4f94-a6f7-24971d20e0cf: APPROVED","traceId":"af533308a32d516295387a8eb1775baf"}
{"service":"order-service","message":"Order 3f0434ce-d8bb-4f94-a6f7-24971d20e0cf placed: status=PAID","traceId":"af533308a32d516295387a8eb1775baf"}
{"service":"order-service","message":"Receipt sent for order 3f0434ce-d8bb-4f94-a6f7-24971d20e0cf","traceId":null}
```

The receipt was sent, but its line has lost its `traceId`. Search by the ID now and you find two lines, with no hint that a third exists.

Oddly, the ID survived a trip across the network to another service, and then got lost inside a single Java process. To see why, we need to know what the ID belongs to and how it travels.

## One order, four spans

Put the switch back with `docker compose up -d order-service`, place a healthy order, and open its trace in Tempo as you did in Chapter 1.

Here is our order from that chapter once more. This time we look at how its four steps fit together:

```text
trace 786b6358d28f85be0edf26c19bcb0874

span                          service          starts at   took
http post /orders             order-service      0.0 ms   10.4 ms
└─ order.payment              order-service      1.6 ms    7.2 ms
   └─ http post               order-service      2.0 ms    6.7 ms
      └─ http post /payments  payment-service    4.8 ms    2.6 ms
```

Each row is a **span**: one piece of work with a name, a start time, and a duration. A **trace** is all the spans that belong to one request. Every span except the first has a **parent**, the span that was active when it started, and that is what gives the trace its tree shape.

Read it from the top. The order service handled `POST /orders` in 10.4 ms. Most of that, 7.2 ms, went to `order.payment`, a span the example adds itself (Chapter 7 shows how). Inside it is the outgoing HTTP call, and inside that is the work the payment service did. Two services appear in one picture, and we wrote no code to join them.

Now look for what is *missing*. The payment span starts 1.6 ms into the request, and there is another 1.6 ms after it ends. We know the code inserts a row before the payment and updates it afterwards, yet no span mentions the database. Spring's starter does not create spans for JDBC calls; a separate project, `datasource-micrometer`, does that, and our example leaves it out. So a gap in a trace means "time passed here, and nobody was measuring it". Keep that in mind for the day the gap is two seconds long.

### Walking between logs and traces

You rarely start with a trace. You start with a suspicious log line and want the trace behind it, or the other way round. In our Grafana, opening a log line in Loki shows an **Open trace** link, and a trace in Tempo offers **Related logs**. Both come from a few lines in the data source configuration:

```yaml
  - name: Loki
    ...
    jsonData:
      derivedFields:                      # log line -> trace
        - name: Trace
          datasourceUid: tempo
          matcherRegex: '"traceId":"(\w+)"'
          url: '$${__value.raw}'
          urlDisplayLabel: Open trace

  - name: Tempo
    ...
    jsonData:
      tracesToLogsV2:                     # trace -> log lines
        datasourceUid: loki
        spanStartTimeShift: '-5m'
        spanEndTimeShift: '5m'
        customQuery: true
        query: '{service_name=~"order-service|payment-service"} |= "$${__trace.traceId}"'
```

The first half finds a trace ID in the log text with a regular expression and turns it into a link. The second half is the text search from Chapter 5, filled in for you. There is no deeper connection between Loki and Tempo than that. They share an ID, which is why losing the ID hurts so much.

## How the ID travels

Between the two services the ID travels in an HTTP header called `traceparent`, whose format is a W3C standard ([W3C, *Trace Context*](https://www.w3.org/TR/trace-context/)). We did not capture the header itself. Built from the IDs of the trace above, it would look like this:

```text
traceparent: 00-786b6358d28f85be0edf26c19bcb0874-cd1e75225702f3b9-01
             |  |                                |                |
             |  trace ID                         parent span ID   flags
             version
```

The parent here is the order service's outgoing `http post` span. When the payment service reads the header, it knows which trace to join and which span to hang its own work under. The last part, `01`, says that this trace is being recorded. We will need it when we get to sampling.

Inside a service there are no headers. The current trace and span are tied to the *thread* handling the request, and the logging system reads them from there. This carrying of the trace from one place to the next is called **context propagation**, and it needs help wherever the work leaves its thread.

```mermaid
flowchart TB
  A["Request thread in order-service"] -->|"traceparent header"| B["Request thread in payment-service"]
  A -->|"context copied to the task"| C["Background thread sending the receipt"]
```
Figure 3. Two places where an order leaves its thread. At each one, something has to carry the trace context across.

Each arrow in Figure 3 can break. Let's break them.

## Break 1: the HTTP client you made yourself

Our `PaymentClient` takes a `RestClient.Builder` in its constructor. That looks like ceremony. Why not one line?

```java
this.rest = RestClient.create(baseUrl);     // instead of builder.baseUrl(baseUrl).build()
```

The code compiles, orders succeed, and the logs say this:

```json
{"service":"payment-service","message":"Payment for order 96b70ba1-78b9-4054-b783-866367d43041: APPROVED","traceId":"18c1a93f2a9c4e0836bc2a1c6c88c303"}
{"service":"order-service","message":"Order 96b70ba1-78b9-4054-b783-866367d43041 placed: status=PAID","traceId":"1fd8c64faad136f9e4229c7a24d99b51"}
```

One order, two trace IDs. The payment service received no `traceparent`, assumed it was the start of something new, and began its own trace. Nothing failed, so nothing told us.

The builder that Spring Boot injects comes with the instrumentation already attached. That instrumentation creates the client span and writes the header. `RestClient.create()`, `RestClient.builder()` and `new RestTemplate()` know nothing about it. So the rule is short: **inject the builder, don't make your own client**. The same goes for `WebClient.Builder`.

A tempting reason to break the rule is a startup error saying no bean of type `RestClient.Builder` could be found. In Spring Boot 4 the builder has its own starter, `spring-boot-starter-restclient`. Add that instead of working around it.

If you want to see this break for yourself, run `patch -p1 < patches/bare-restclient.patch`, rebuild with `./gradlew bootJar && docker compose up --build -d`, and place an order. To take the change out again, run `patch -R -p1 < patches/bare-restclient.patch` and rebuild.

## Break 2: work on another thread

Now back to our receipt. `ReceiptSender.send()` is marked `@Async`, so it runs on a different thread, and the trace context stayed behind on the first one.

For Spring Boot's own executor, the thread pool that normally runs `@Async` methods, one property fixes it:

```yaml
spring:
  task:
    execution:
      propagate-context: true
```

Boot then copies the context onto the worker thread along with each task. With the property on, the receipt line has the same ID as the other two. The default is `false`, and that is deliberate. As Brian Clozel of the Spring team [put it in 2024](https://github.com/spring-projects/spring-boot/issues/34622#issuecomment-2243465681), "Setting up context propagation by default for all executors would create significant overhead, even if the use case doesn't require it."

So is the problem solved? Only until someone adds an executor. Suppose a teammate needs a separate thread pool and writes an ordinary bean:

```java
@Bean
Executor receiptExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(4);
    return executor;
}
```

We tried this bean, with `propagate-context` still set to `true`, and the receipt line went back to `"traceId":null`. This one is nasty, because the configuration still looks right. The Spring Boot documentation explains it: "when a custom Executor bean is registered, the auto-configured AsyncTaskExecutor backs off" ([Spring Boot Reference, "Task Execution and Scheduling"](https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html)). The property configures Boot's executor, and Boot's executor is no longer there.

Your own executor needs the copying step added by hand:

```java
@Bean
Executor receiptExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(4);
    executor.setTaskDecorator(new ContextPropagatingTaskDecorator());
    return executor;
}
```

With the decorator, the ID came back. (If you added either bean to your copy, delete it and rebuild before you go on.) `ContextPropagatingTaskDecorator` is a Spring class, in `org.springframework.core.task.support`. Alternatively, build your executor from Boot's injected `ThreadPoolTaskExecutorBuilder`, which applies the property for you.

The general lesson covers more than `@Async`. Whenever you hand work to a thread yourself, with `new Thread(...)` or a bare `CompletableFuture`, ask who carries the context.

> **A note on Kafka.** Messages have the same problem as HTTP calls: the trace has to travel in the message headers. Spring for Apache Kafka can do this, but it is off by default on both sides. The properties are `spring.kafka.template.observation-enabled` and `spring.kafka.listener.observation-enabled`. We have not run this one here.

## Break 3: the error line that matters most

The third break is the unkindest. Tell the payment service to fail every request, then place an order:

```bash
./scripts/faults.sh 0 1 0
```

The caller gets a 502. Here is the error each service logged, again cut down to a few fields:

```json
{"level":"ERROR","logger":"org.apache.catalina.core.ContainerBase.[Tomcat].[localhost].[/].[dispatcherServlet]","message":"Servlet.service() for servlet [dispatcherServlet] in context with path [] threw exception [Request processing failed: java.lang.IllegalStateException: simulated payment failure] with root cause","traceId":null,"error":"java.lang.IllegalStateException"}
{"level":"ERROR","logger":"com.example.orders.ApiExceptionHandler","message":"Payment call failed","traceId":"e6e4b55b54aae3c74ea9d6a2456ebc58","error":"org.springframework.web.client.HttpServerErrorException$InternalServerError"}
```

The first line, from the payment service, holds the real cause, and it has no trace ID. If you search by the order's trace ID, you find the order service complaining but not the exception behind it.

The `logger` field tells us why. The line was written by Tomcat, after the exception had passed through all of Spring. By then the request's span is no longer active. The Spring Framework documentation says as much: error handling in the servlet container typically happens "at a lower level and won't have any active observation or span" ([Spring Framework Reference, "Observability Support"](https://docs.spring.io/spring-framework/reference/integration/observability.html)).

The second line shows the cure. It was written by `ApiExceptionHandler`, the class from Chapter 5. That class is a `@RestControllerAdvice`, so it catches the exception while the request is still inside Spring, and whatever it logs still has its ID. In a real service, add a last handler for `Exception` that logs the error and returns a 500, so that an unexpected failure is caught in the same way. Let that class extend Spring's `ResponseEntityExceptionHandler`, which [already handles Spring MVC's own exceptions](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html) with their proper status codes. Otherwise your last handler catches those too, and ordinary 404s and 400s turn into 500s. We have not run that variant here. Our payment service goes without one so that you can see the difference. Run `./scripts/faults.sh 0 0 0` before you move on.

## An ID without a trace

Suppose every arrow works. You copy a trace ID from an error line, paste it into Tempo, and get nothing. What broke this time?

Probably nothing. Storing every trace of a busy service can be a lot of data, so systems keep only some of them. This is called **sampling**, and Spring Boot does it unless told otherwise: "By default, Spring Boot samples only 10% of requests to prevent overwhelming the trace backend", which here is Tempo ([Spring Boot Reference, "Tracing"](https://docs.spring.io/spring-boot/reference/actuator/tracing.html)).

Our example records everything:

```yaml
management:
  opentelemetry:
    tracing:
      export:
        otlp:
          endpoint: http://tempo:4318/v1/traces
  tracing:
    sampling:
      probability: 1.0
```

With this setting, we placed 30 orders and found all 30 logged trace IDs in Tempo. Then we restarted the order service with `SAMPLING=0.1` and placed 100. All 100 log lines had a trace ID, but only 14 of those IDs existed in Tempo. (Each request is a separate roll of the dice, so 14 is a normal result for 10%. A plain `docker compose up -d order-service` brings the setting back to 1.0.)

So **a trace ID in a log proves only that the request had an ID**, not that its trace was kept. The ID is still useful without the trace, because it still finds all the log lines of that request in both services.

The decision is made once, at the start, and passed along. That is the job of the flag at the end of `traceparent`: with Boot's default sampler, the payment service follows the decision the order service made. You get a whole trace or none, rather than half of one.

### How much should you keep?

Let your traffic decide. OpenTelemetry's documentation suggests sampling when you generate 1,000 or more traces per second, and not bothering at tens of small traces per second or lower ([OpenTelemetry, "Sampling"](https://opentelemetry.io/docs/concepts/sampling/)). Many first services sit comfortably in the second group, where `1.0` is a reasonable choice. Whatever you pick, write the number in your configuration so that nobody has to discover the default during an incident.

Health checks count as traffic too. In our example, calls to `/livez` and `/readyz` on port 8080 each produced a trace, while Prometheus scrapes on port 8081 produced none.

There is a catch in deciding at the start: nobody knows yet whether the request will fail. The same OpenTelemetry page warns that "you cannot ensure that all traces with an error within them are sampled with head sampling alone." *Head* sampling is what we have been doing. The alternative, *tail* sampling, waits until a trace is finished and then decides, so it can keep every error and every slow request. It needs an extra component between your services and Tempo, and your services must send it everything. Chapter 10 says when that becomes worth it.

### Where traces are sent

Look at the `endpoint` line once more. If no endpoint is set, Boot creates no trace exporter, and no trace leaves the application. On the other side, Tempo has to listen on a matching port:

```yaml
distributor:
  receivers:
    otlp:
      protocols:
        http:
          endpoint: "0.0.0.0:4318"
```

OTLP is OpenTelemetry's protocol for sending signals. By convention it uses port 4318 over HTTP and 4317 over gRPC, and Boot uses HTTP by default, so 4317 is a classic wrong turn. Spring Boot 4.2 also has a common property for all signals, `management.opentelemetry.otlp.endpoint`. We use the one just for traces because traces are the only thing we send this way. Property names differ in older versions; Appendix B lists them.

## Two official answers

If you search for "Spring Boot OpenTelemetry", you soon meet two official recommendations that disagree. They deserve half a page, because mixing them causes real trouble.

We use Spring's own starter, `spring-boot-starter-opentelemetry`. You add a dependency, and the Micrometer instrumentation already inside Spring produces your spans. The Spring team writes, "We may be biased, but this is our favorite option to get observability in a Spring Boot application" ([Moritz Halbritter, "OpenTelemetry with Spring Boot"](https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/), 2025).

The OpenTelemetry project says something else: "The default choice for instrumenting Spring Boot applications is the OpenTelemetry Java agent with bytecode instrumentation" ([OpenTelemetry, "Spring Boot starter"](https://opentelemetry.io/docs/zero-code/java/spring-boot-starter/), read December 2026). The agent is a jar you attach when starting the JVM. It rewrites library classes as they load, so your code doesn't change, and OpenTelemetry offers similar no-code setups for several other languages. The Spring article's objection is that the agent has to keep up with the versions of your libraries, because it modifies their bytecode.

We chose the starter for this book because one API then covers both metrics and spans, which Chapter 7 relies on. If your company runs services in several languages and wants a similar setup for all of them, the agent is a sensible choice. We have not run it here, and we know of no benchmark that compares the two, so don't choose on a claim about speed. Do choose one, though. Running both can record every request twice.

## My trace is missing. Now what?

"Send one, see one" from Chapter 3 works for traces too: place one order, then look for its trace. When it isn't there, check in this order. The cheap and common causes come first.

1. **Did you wait a few seconds?** Spans are sent in batches, every five seconds by default.
2. **Is the request sampled?** Check `management.tracing.sampling.probability`. If you never set it, nine out of ten traces are missing on purpose.
3. **Is there an endpoint, and is it the right one?** The property we use should be set, use port 4318 for HTTP, and end in `/v1/traces`.
4. **Does the log line have a trace ID at all?** If no line in the service has one, tracing isn't active: look for the starter in your dependencies.
5. **Does the other service show a different ID?** Find the HTTP client and check that it was built from the injected builder.
6. **Is the ID missing only in background work?** Check `propagate-context`, then look for an `Executor` bean that somebody added.
7. **Is it missing only on a 500?** The container logged the exception. Catch and log it in a `@RestControllerAdvice` class.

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

And for all that, the graph is useless. A series that says "2.0" tells you nothing about a trend. The support question is a good one, but the right place for it is the orders table.

The cost lands in two places. Your own application pays first, because Micrometer keeps every one of those counters in memory; its documentation warns of "potentially leading to millions of time series and excessive memory consumption" ([Micrometer, "High Cardinality Tags Detector"](https://docs.micrometer.io/micrometer/reference/concepts/high-cardinality-tags-detector.html)). Then Prometheus pays. Cloudflare, which runs it at a huge scale, describes how this ends: a metric "creates a huge number of time series, causes Prometheus to run out of memory and you lose all observability as a result" ([Cloudflare, "How Cloudflare runs Prometheus at scale"](https://blog.cloudflare.com/how-cloudflare-runs-prometheus-at-scale/), 2023). One label can blind you to every service at once.

How many values are acceptable? As a general guideline, the Prometheus documentation suggests you "try to keep the cardinality of your metrics below 10" ([Prometheus, "Instrumentation"](https://prometheus.io/docs/practices/instrumentation/)), with only a handful of exceptions across the whole system. A more practical question is whether you can write down the full list of values today. Payment methods: yes. Order results: yes. Customers, email addresses, order IDs, error messages: no.

(If you tried this with `patches/cardinality.patch`, take it out again with `patch -R -p1 < patches/cardinality.patch` and rebuild.)

### The same leak without writing a metric

You can cause this without ever touching Micrometer. Engineers at Woowahan Bros, the food delivery company from Chapter 2, [described in 2019](https://techblog.woowahan.com/2628/) a memory leak that came from a line like the first one here:

```java
restClient.get().uri("/find/" + id)       // a new URI for every id
restClient.get().uri("/find/{id}", id)    // one URI template
```

(We have written it with today's `RestClient`; their original used an older client and an older metrics library.) Both lines send the same request. But the framework measures HTTP calls for you and labels them by URI. The second line gives it a template, so all calls share one label value. In the first, the ID is already glued into the string, and every ID becomes a value of its own.

It can also hide in a library setting. In 2025 the Korean online store 11st [wrote about memory that kept climbing](https://11st-tech.github.io/2025/05/29/maxdsc-memory-issue/) in a Spring Boot 3.2.1 service. They traced it to a load balancer setting that recorded raw URIs, complete with product and member numbers. Their load test had not caught it because it used only a small set of products and members. Test data is often far more uniform than real customers, so a series count that looks calm before release proves little.

Spring Boot has a safety net here: for its HTTP server and client metrics, it stops at 100 different `uri` values by default. That protects your memory, but not your visibility, because URIs that arrive after the limit are not measured. Treat it as an airbag, and write the template.

The rule also holds outside Prometheus. Loki's labels work in much the same way, which is why our logs carry a single label, `service_name`, while order IDs and trace IDs stay inside the JSON line. The documentation is blunt about labels with unbounded values: "This will always result in big problems for Loki" ([Grafana Labs, "Label best practices"](https://grafana.com/docs/loki/latest/get-started/labels/bp-labels/)).

## When to leave the code alone

Once you know how to add spans and metrics, it is tempting to add them everywhere. Hold back a little. A trace with four meaningful spans can be read at a glance. A trace with forty, one for every private method, makes you search again, and we came here to stop searching.

The framework already measures the edges of your service: requests in, HTTP calls out, the connection pool, the JVM. Add your own signal where the framework can't know the meaning, as with an order's result, or where a slow step would otherwise be an unexplained gap in the trace. If you can't say which question a new signal answers, wait until somebody asks one.

## Where does this value go?

When you do have a new fact to record, three questions, asked in order, usually settle its place.

1. **Will I want to graph it or be alerted on it, and can I list all its values today?** Make it a metric label. If the value itself is the number, such as a duration or a count, make it the metric.
2. **If not, does it help explain where one request spent its time?** Make it a span attribute: a high-cardinality value on the observation.
3. **Do I need it later, even for requests whose trace was not kept?** Put it in the log line, as a field or in the message. A value can be both here and on the span, as our order ID is.

Before any of the three, there is one check from Chapter 5. If it is a password, a token, or personal data you have no reason to keep, it goes nowhere.

# Chapter 8. Alerts Worth Waking Up For

> Instance x is abnormal.

This is a real alert name. It is one of the unhelpful ones quoted in a study of more than four million alerts at Huawei Cloud ([Yang et al., "Characterizing and Mitigating Anti-patterns of Alerts in Industrial Cloud Systems," DSN 2022](https://doi.org/10.1109/DSN53405.2022.00047)).

Now read it again as a message on your phone at 3 a.m. Abnormal how? Are customers affected? Is there something you are supposed to fix, or can you go back to sleep? It answers none of that, so you open your laptop and start guessing.

Until now, a person had to look at our dashboard to notice a problem. In this chapter the system starts calling us. When may it do that?

## What an interruption costs

While you are on-call, you carry a phone, keep a laptop within reach, and are expected to respond at any hour.

One pointless interruption costs some sleep. A steady stream costs trust. After the tenth alert that needed no action, you will silence the eleventh without reading it, and the eleventh may be the real one. This is called *alert fatigue*. The Huawei Cloud researchers also surveyed 18 on-call engineers, and 17 of them said that alert storms, which the study counts as more than 100 alerts an hour in one region, greatly fatigued them.

The good news is that this can be repaired. One Korean developer describes finding the warnings that people had learned to ignore, then deleting them or adjusting their thresholds. By the author's own count, warnings fell from 10,553 to 453 a month ([computerphilosopher, velog, 2026](https://velog.io/@skynet/%EC%95%8C%EB%A6%BC-%EA%B0%9C%EC%88%98%EB%A5%BC-95.7-%EC%A0%88%EA%B0%90%ED%95%98%EC%97%AC-%EC%95%8C%EB%A6%BC-%ED%94%BC%EB%A1%9C%EB%A5%BC-%EA%B0%9C%EC%84%A0%ED%95%9C-%EC%9D%B4%EC%95%BC%EA%B8%B0)).

So which conditions deserve an alert? A natural first idea is CPU above 90%. But a service can run at 95% CPU while every customer is served quickly, and it can fail every order at 5% CPU because it is waiting for something else. High CPU is a possible *cause*. What users feel is a *symptom*: orders fail, or orders are slow. The Prometheus documentation puts it like this:

> "keep alerting simple, alert on symptoms, have good consoles to allow pinpointing causes, and avoid having pages where there is nothing to do."

([Prometheus documentation, "Alerting"](https://prometheus.io/docs/practices/alerting/))

We already have a symptom to use. The error ratio from Chapter 4 says what share of customers cannot order. CPU, heap and the connection pool stay on the dashboard, where they help once we are awake.

The other decision is how loudly to ask. A **page** interrupts a person now, day or night. A **ticket** waits in a queue until working hours. Orders failing for a third of your customers is a page. A disk that will be full in two weeks is a ticket. If nobody would do anything about a condition, now or next week, it needs neither.

## The first rule

Here is `OrdersHighErrorRatio`, the first half of `observability/prometheus/rules-basic.yml`:

```yaml
groups:
  - name: orders-basic
    rules:
      - alert: OrdersHighErrorRatio
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))
            > 0.05
        for: 2m
        labels:
          severity: page
        annotations:
          summary: 'Customers cannot order: {{ $value | humanizePercentage }} of orders fail'
          runbook_url: https://example.com/runbooks/orders-failing
```

The `expr` is the error ratio query you know, with `> 0.05` at the end. In PromQL a comparison works as a filter. If the ratio is above 5%, the query returns it. Otherwise it returns nothing. Prometheus runs the expression every 15 seconds, and any result means the condition is true.

The `for: 2m` line asks the condition to stay true for two minutes before anyone hears about it. During that time the alert is *pending*. If the condition still holds afterwards, the alert is *firing*. If the ratio falls back below 5% within two minutes, nobody is woken, and in exchange a real problem reaches you at least two minutes late.

`severity: page` is only a label. Nothing in Prometheus knows what a page is, but the next component can use the label to decide who gets disturbed. The two annotations are for the human being. Compare "Customers cannot order: 38.69% of orders fail" with "Instance x is abnormal." The first tells you who is hurt and how badly, and `runbook_url` tells you what to do about it. The address in our example is a placeholder. Yours should open a real page.

After any change to a rule, ask Prometheus to check the syntax before you rely on it:

```console
$ docker compose exec -T prometheus promtool check config /etc/prometheus/prometheus.yml
Checking /etc/prometheus/prometheus.yml
  SUCCESS: 2 rule files found
 SUCCESS: /etc/prometheus/prometheus.yml is valid prometheus config file syntax

Checking /etc/prometheus/rules-basic.yml
  SUCCESS: 2 rules found
...
```

Valid syntax is only half of it. A rule with a misspelled label is perfectly valid and will never fire. "Send one, see one" applies to alerts too, so break something on purpose and watch the alert arrive. Start the load with `./scripts/load.sh 10 600`, slow the payments down with `./scripts/faults.sh 3000 0 0`, and open `localhost:9090/alerts`.

![Figure 4. Prometheus during the slow-payment test: two alerts fire, one stays quiet.](example/captures/alerts-firing.png){alt="The Alerts page of Prometheus. OrdersHighErrorRatio and OrdersErrorBudgetBurnFast are marked as firing, and OrderServiceDown is inactive."}

Chapter 9 is about finding out what went wrong there. For now, look at the alert that stayed quiet and ask what it is for.

## A dead service has no errors

Let's try a different failure. Repair the payments with `./scripts/faults.sh 0 0 0` and give the alerts about five minutes to go quiet. Then keep orders coming, starting the load script again if it has finished, and stop the whole order service with `docker compose stop order-service`. No customer can order at all, which is as bad as it gets. What does `OrdersHighErrorRatio` say?

Nothing. In our run it stayed inactive for the whole check, while 321 orders got no answer. The reason is simple once you see it. The order service counts its own errors, and a stopped process counts nothing. The callers know that something is wrong, but Prometheus never talks to the callers. The query returned an empty result, and an empty result cannot be above 5%.

This is why the second rule exists:

```yaml
      - alert: OrderServiceDown
        expr: up{job="order-service"} == 0
        for: 1m
        labels:
          severity: page
        annotations:
          summary: Prometheus cannot reach order-service
          runbook_url: https://example.com/runbooks/orders-failing
```

`up` comes from Prometheus itself, as we saw in Chapter 3. It becomes 0 when a scrape fails, so it needs no cooperation from the dead service. In the same run this alert was pending ten seconds after the stop and firing 65 seconds after it. When you have seen it fire, stop the load script with Ctrl+C and run `docker compose start order-service`.

Whenever you write an alert, ask what it does when its data disappears. Usually it goes silent, and silence looks exactly like health.

## From a rule to a phone

A firing alert in Prometheus has not told anyone yet. It has three more steps to go.

```mermaid
flowchart LR
  P["Prometheus"] -->|firing alerts| A["Alertmanager"]
  A -->|routes| N["Chat, email or paging service"]
  N --> H["Person on-call"]
```

Figure 5. The path of an alert. Our example ends at Alertmanager.

Prometheus decides *whether* something is wrong. Alertmanager decides *who hears about it*. It collects firing alerts, groups related ones so that a single problem does not become fifty messages, and passes them to a receiver. This is our complete `alertmanager.yml`:

```yaml
route:
  receiver: nobody-yet
  group_by: [alertname]

receivers:
  - name: nobody-yet      # no notifier configured: alerts stop here
```

The receiver's name is honest. Alerts reach Alertmanager, where you can see them at `localhost:9093`, and go no further. In a real system you would configure a chat channel for tickets and an on-call service for pages. We have not run a notifier here, so take its settings from the [Alertmanager documentation](https://prometheus.io/docs/alerting/latest/configuration/).

Once it is connected, test the whole path. Stop a test instance and wait until a phone actually rings. Tokens expire, channels get renamed, and people leave the team. An alert that fired and reached nobody is one more quiet failure, like the ones we began this book with.

Even a ringing phone is only a start. The reliability team at Woowahan Bros writes (our translation): "This is because an alarm firing does not by itself start the actual response" ([Woowahan Bros SRE, 2026](https://techblog.woowahan.com/25189/)). Somebody has to acknowledge it, and then that person needs to know what to do.

## A runbook for the person you will be at 3 a.m.

A *runbook* is a short page that says what an alert means and what to do first. This is ours, `runbooks/orders-failing.md`:

```markdown
# Orders are failing

**Alerts:** OrdersHighErrorRatio, OrdersErrorBudgetBurnFast, OrderServiceDown
**What customers see:** they press "Order" and get an error.

## 1. Look (two minutes)

1. Open the "Order Service" dashboard. Since when? All orders or some?
2. Is `order-service` up? In Prometheus: `up{job="order-service"}`
3. What do the errors say? In Grafana, Loki:
   `{service_name="order-service"} | json | log_level="ERROR"`
4. Open the trace of one failed order and of one slow one. Where does the time go?

## 2. Stop the damage

- Was something deployed or changed just before it started? Roll it back first.
- Is a service we call slow or failing? Tell its team now, with a trace ID.
- Is `order-service` down? Restart it, and keep the logs of the old instance.

Changing the connection pool size is not on this list. Find out who holds the
connections first.

## 3. Ask for help

After 15 minutes without a cause, call the next person. That is expected of you.

## 4. When it is over

- Watch the dashboard for 15 minutes.
- Write down: when it started, how we noticed, what stopped it.
```

Notice what it assumes about its reader: tired, nervous, and perhaps on-call for the first time. It gives queries to paste. It puts stopping the damage before understanding it. (*Rolling back* means deploying the previous version again.) Section 3 may be the most valuable part, because a junior developer who doesn't know when asking for help is allowed will wait far too long.

If you cannot write such a page for an alert, the alert probably shouldn't page anyone. The alert, the runbook and the dashboard belong together, so write them on the same day.

When you inherit a set of alerts, you can review them against six patterns that the Huawei Cloud study found harmful:

| Anti-pattern | Question to ask |
|---|---|
| Unclear name or description | Would a stranger know who is affected? |
| Misleading severity | Does this page need a person *now*? |
| Improper or outdated rule | Does it still match how the system works? |
| Transient or toggling | Does it switch on and off by itself? |
| Repeating | Does it keep telling us what we already know? |
| Cascading | Does one failure set off twenty alerts? |

(The names are from the study. The questions are ours.)

## Why 5%? Promises and budgets

There is one weak spot in `OrdersHighErrorRatio`. Where does 5% come from? We made it up. If 4% of orders fail all weekend, nobody is told, and one customer in twenty-five has a bad weekend. If we lower the number to 0.1%, a few unlucky requests at night will wake us. The threshold should come from something better than a feeling.

Let's start from what we want to promise. "Orders should work" is too vague to check. This one can be checked:

> 99.9% of `POST /orders` requests get an answer that is not a server error, measured over 30 days.

The thing we measure, the share of good requests, is a **service level indicator**, or SLI. The target we set for it, 99.9% over 30 days, is a **service level objective**, or SLO. The remaining 0.1% is the **error budget**: the amount of failure we have agreed to live with. If the service were completely down, that budget would last 43.2 minutes at steady traffic, because 0.1% of 30 days is 43.2 minutes. Always name the period. Over 28 days, the same 99.9% allows 40.32 minutes.

The word "budget" fits well. You may spend it on a risky release or a planned migration. If it is nearly gone in the second week, that is an argument for fixing reliability before adding features. And the target is below 100% on purpose, since every change carries some risk and a promise of perfection would forbid all of them.

Now the alert can ask a better question: how fast are we spending the budget? Google's *Site Reliability Workbook* calls this the **burn rate**: "how fast, relative to the SLO, the service consumes the error budget" ([ch. 5, "Alerting on SLOs," 2018](https://sre.google/workbook/alerting-on-slos/)). To calculate it, divide the error ratio by the budget. With 0.1% of orders failing, the burn rate is 1 and the budget lasts exactly 30 days. With 1% failing it is 10, and the budget lasts three days.

The Workbook suggests paging when 2% of the monthly budget disappears within one hour. Thirty days have 720 hours, and 2% of 720 is 14.4. So a page is due at a burn rate of 14.4, which for our SLO means an error ratio of 1.44%.

## The burn-rate alert

The file `rules-slo.yml` puts this into practice:

```yaml
groups:
  - name: orders-slo
    rules:
      - record: job:orders_errors:ratio_rate5m
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))

      - record: job:orders_errors:ratio_rate1h
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[1h]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[1h]))

      # SLO 99.9% over 30 days: the error budget is 0.001 of all orders
      - alert: OrdersErrorBudgetBurnFast
        expr: |
          job:orders_errors:ratio_rate1h > (14.4 * 0.001)
            and
          job:orders_errors:ratio_rate5m > (14.4 * 0.001)
        labels:
          severity: page
        annotations:
          summary: Orders are failing fast enough to use 2% of the monthly error budget in one hour
          runbook_url: https://example.com/runbooks/orders-failing
```

The first two entries are *recording rules*. Prometheus calculates each expression at every evaluation and stores the result under a new name, which keeps the alert short and readable.

Why two windows? The one-hour window says that enough has gone wrong to matter. On its own it has an annoying habit: after a bad ten minutes, it would keep firing long after the service had recovered, because those errors stay in the window for an hour. The five-minute window says that it is *still* happening. Requiring both gives an alert that ignores small blips and goes quiet soon after the problem ends.

In our slow-payment test this alert fired after 32 seconds, and `OrdersHighErrorRatio` after 166. Don't expect 32 seconds in production. Our example had been running for only a short while, so its one-hour window held little healthy traffic, and a few errors were enough to push the ratio up. With a full hour of healthy orders at the same rate, the same failure would need about a minute and a half to cross 1.44%, which is still sooner than the rule that waits two minutes. That figure is arithmetic and assumes the 62% of orders that were failing late in our test.

The bigger advantage shows with slow damage. Suppose 2% of orders start to fail and it goes on all night. The 5% rule never notices. The burn rate is 20, so this alert fires once the hour contains enough of it, after about 43 minutes. That is why a real system would keep `OrdersErrorBudgetBurnFast` and drop `OrdersHighErrorRatio`. Both are active in the example only so that you can compare them. `OrderServiceDown` stays in any case, because a dead service burns no measurable budget either.

The Workbook's full recommendation for a 99.9% SLO has two more rows:

| Severity | Long window | Short window | Burn rate | Budget used |
|---|---|---|---|---|
| Page | 1 hour | 5 minutes | 14.4 | 2% |
| Page | 6 hours | 30 minutes | 6 | 5% |
| Ticket | 3 days | 6 hours | 1 | 10% |

Each row catches a slower leak than the one above it. We built only the first, and it is a fine place to start.

One warning before you copy this to a small service. Burn rates need traffic. If you receive ten orders an hour and one fails, the hourly error ratio is 10% and the burn rate is 100, so a single failure can page you. Our suggestion for so little traffic, which is not an established rule, is a ticket for each failed order, or a rule that also asks for a minimum number of failures.

And the promise we wrote covers only failure, not slowness. If you want to practice, write an SLO for speed using the "share under 500 ms" query from Chapter 4. During our test, orders that took almost five seconds and then succeeded counted as perfectly good.

Now try it for the service you work on. Fill in the blanks, ideally with someone who talks to customers:

> "______% of ______ will ______, measured over ______ days. We will wake someone when ______."

If the last blank is hard to fill, you have found the conversation your team needs to have before anyone writes another alert.

# Chapter 9. One Incident, from Alert to Fix

It is 12:46:07, and `OrdersHighErrorRatio` is firing. "Customers cannot order: 38.69% of orders fail." The clock is running, and it is your turn.

This is the incident we have been preparing for since Chapter 1. You can cause it yourself. Begin with a clean example, because errors from Chapter 8 may still be inside the one-hour window, and then the burn-rate alert would fire almost as soon as the first orders fail:

```bash
docker compose down
docker compose up -d
```

This also throws away Prometheus's history. When `localhost:8081/actuator/health` answers again, start the load in one terminal, wait a minute, and then make every payment take three seconds:

```bash
./scripts/load.sh 10 600       # terminal 1
./scripts/faults.sh 3000 0 0   # terminal 2
```

All the times and numbers below come from one run on our laptop. The script managed about nine orders per second, and we let it run for seven minutes. (`OrdersErrorBudgetBurnFast` had already fired two minutes earlier, for the reasons in Chapter 8. We follow the simpler alert here.) Your numbers will differ, but the shape should be the same. Pretend for now that you never saw the second command.

## Two minutes of looking

The runbook from Chapter 8 says to open the dashboard first.

![Figure 6. The dashboard during the incident. The pool fills up first, and the errors follow.](example/captures/dashboard-incident.png){alt="The Order Service dashboard from 12:42 to 12:46. At about 12:43:45 the pool reaches 10 active connections with about 18 requests waiting, and latency jumps to around five seconds. Just after that, the error ratio starts climbing toward 40 percent. The JVM panel stays flat."}

Start with *since when*. The latency, error and pool panels were all flat until about 12:43:30, and then they moved almost together. The JVM panel barely changed, so we can put memory and garbage collection aside.

The alert was a little polite. Its 38.69% is an average over five minutes, and part of those five minutes was still healthy. Over the last minute alone, 5.5 orders per second failed and 3.3 succeeded, so about 62% of orders were being turned away. When an alert has just fired, expect the present to be worse than the number in the message.

The same five-minute window explains why the traffic and paid-orders lines keep climbing. There was no rush of customers. We had started the load only a minute before the fault, so the window was still filling up. The paid-orders line does show that some customers get through.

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

![Figure 7. A slow order that succeeded: a gap of almost two seconds, then three seconds in payments.](example/captures/trace-slow-order.png){alt="Trace of a slow order in Grafana. The order request takes 4.96 seconds. Nothing is recorded for almost the first two seconds, then the payment call fills the remaining three."}

The payment service took three seconds to answer, and that accounts for the right-hand part of the picture. On the left is a gap, about 1.95 seconds long, with no span at all. Our setup records no spans for database work, so a gap is all we can see of the wait for a connection. This order was lucky: it got one just before the two-second limit.

Put the two traces side by side and the story turns around. The failing orders have nothing to do with payments directly. They are waiting for connections, and the connections are held by *other* orders, which are waiting for payments. The database itself isn't slow at all. Once the payment had returned, this order needed only about three more milliseconds, including its last database update.

A little arithmetic confirms it. If ten connections are each held for three seconds, the service can finish 10 / 3 = 3.3 orders per second. That is exactly the rate of paid orders we measured. About nine arrive each second, so the rest queue up, and most of them give up.

Each signal did a different job here. Metrics gave us the start, the size, and the full pool. The log named the error. Only the traces showed where the time went.

## Stop the damage first

In a real incident, you would act before finishing this analysis. As soon as a trace shows three seconds inside the payment service, tell that team and send them the trace ID. If something had been deployed at 12:43, you would roll it back without waiting for proof. This is **mitigation**: ending the harm to customers. The **fix**, which removes the cause, can wait for daylight.

That order is common practice, and there is some evidence that it works. In one study of 152 high-severity incidents in Microsoft Teams, "nearly 80% of incidents were mitigated without a code or configuration fix," and rolling back alone ended 22.4% of them ([Ghosh et al., "How to Fight Production Incidents?", SoCC 2022](https://doi.org/10.1145/3542929.3563482)). It is a single large service, so don't expect the same percentages at your company.

In our run, payments recovered at 12:46:19 because we switched the fault off with `./scripts/faults.sh 0 0 0`. The investigation above used stored data, and yours can too. Signals outlive the incident.

## The tempting fix

Now it is daylight. Let's try the obvious change after all, since the log practically begged for it. We repeated the slowdown for 60 seconds with a pool of 20 and again with 50. (If your first load script is still running, stop it before you try this.)

```bash
POOL_SIZE=20 docker compose up -d order-service
until curl -sf localhost:8080/readyz; do sleep 1; done   # wait until it is ready
./scripts/faults.sh 3000 0 0
./scripts/load.sh 10 60
```

| Pool size | Orders placed | Orders failed (503) | p95 | Most connections seen in use | Most seen waiting |
|---|---|---|---|---|---|
| 20 | 524 | 110 | 5.6 s | 20 | 18 |
| 50 | 518 | 0 | 3.2 s | 27 | 0 |

(p95 is estimated from histogram buckets, and pool values are read only every 15 seconds.)

Twenty connections were not enough. With fifty, the errors disappeared. Is the problem solved?

The errors are hidden, and the slowness remains. Every order still waits three seconds for its payment, and 27 connections sit idle in the hands of requests that are not using them. We have only moved the limit. If payments took six seconds, nine orders per second would want about 54 connections by the same arithmetic, and we would be back at 12:46. Meanwhile, the database has to keep a larger number of connections open, and it has limits of its own.

Kakao Pay, a Korean payment company, met the same temptation. After each deployment, one of its services had connection timeouts. The team raised the pool from 30 to 50, and it didn't help. HikariCP's metrics in Grafana then showed that connections were being held longer only right after a deployment. The cause was a JVM that had not warmed up yet: a freshly started JVM is slow until it has compiled the code it runs most. Running its busiest code at startup, before real traffic arrived, fixed the problem. One heading in the post, in our translation, is worth pinning above your desk: "A connection timeout may not be a connection problem" ([Eden, Kakao Pay, 2026](https://tech.kakaopay.com/post/jvm-warm-up/)).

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

To try it, run `patch -p1 < patches/release-connection.patch` and rebuild with `./gradlew bootJar && docker compose up --build -d`, which also puts the pool back to 10. Once the service is ready, set the slowdown and run the load as before.

Each statement now borrows a connection for itself and returns it at once. We ran the same slowdown with the original pool size of 10. All 519 orders succeeded, and no scrape found a single connection in use.

Be careful about what this solved. p95 was still 3.2 seconds, just as with the pool of 50, because payments were still slow. What changed is that slow payments no longer use up the database connections, whatever the pool size. Any other request that needs the database can have one.

There is a price, too. With the transaction, a failed payment call rolled the new order back. Without it, the order is already saved, so if the payment call fails or the process dies in between, the row stays `PENDING`. We made one payment fail each way to check: with the original code, looking up the order returned a 404, and with the patch it came back as `PENDING`. A real shop needs a job that finds such orders and asks the payment service what happened to them. For most services that is a fair trade, but it should be a decision and not a surprise.

The error handling needs a look as well. Without a transaction, an exhausted pool should surface as `CannotGetJdbcConnectionException`, so the handler that turns `CannotCreateTransactionException` into a 503 would have to cover that one too. We read this in Spring's source code and did not run it.

## How long should we wait?

One question is left. Why should an order wait three seconds, or thirty, for payments? We added a read timeout of one second to the patched service. In `order-service/src/main/resources/application.yaml`, it goes under the existing `spring:` key:

```yaml
spring:
  http:
    clients:
      read-timeout: 1s
```

Rebuild, and repeat the slowdown and the load once more.

With payments still taking three seconds, p95 dropped to 1.1 seconds and the pool stayed free. And all 526 orders failed with a 502.

So the timeout protected the *service*. It didn't save one order, and with payments this slow it turned slow successes into fast failures. It also leaves some doubt, because the payment service may finish charging after we have stopped listening. Those `PENDING` orders need checking. You still want a timeout, since without one a stuck dependency can tie up your request threads. Choose it from what payments normally need, with some room to spare. The orders themselves will only work again when payments do. In the example, that takes one more `./scripts/faults.sh 0 0 0`.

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

# Chapter 10. Where to Go Next

Our incident note ended with a question: what would have told us sooner? In our case the answer was small, one more alert. For the service you go back to at work, the answer may be "almost anything," because it may have no useful signals yet.

So let's put what you know into an order you can follow, and then look at what this book left out.

## A plan for the first week

You don't need the whole stack before any of it helps. Each step below is useful by itself, and each makes the next one easier.

1. **Health.** Add Actuator, move it to its own port, and expose only the endpoints you use. Check that liveness does not depend on the database.
2. **Numbers.** Let Prometheus scrape the service and build a dashboard with traffic, error ratio and latency. Add the connection pool below them.
3. **Logs.** Switch the console to JSON and collect it in one place. Look for secrets and personal data in the output before anyone else does.
4. **Traces.** Add tracing, send one request, and find it in the trace store and in the logs. Repeat this for an `@Async` method if you have one.
5. **One business number.** Choose the count that would worry your boss if it dropped to zero.
6. **One alert.** Page on symptoms, link a runbook, and make a real phone ring. Add a second alert for a service that has disappeared.

If your team already has a monitoring product, keep it. The same questions apply, and only the screens look different.

Then wait before adding more. A few weeks of real use will show you which questions you still can't answer, and those are the best guide to what comes next.

## What we left out, and when you'll need it

None of this is part of our example, and we did not run it there. Treat each item as a pointer, and read the linked documentation before you build on it.

**A Collector.** Our services send traces straight to Tempo. The OpenTelemetry Collector is a separate process that sits in between. It receives signals, changes or filters them, and passes them on. It starts to pay off when several services need the same treatment, such as removing a sensitive attribute, or when you want to change the backend without touching every application.

**Tail sampling.** Chapter 6 introduced the idea: decide after a request has finished, and keep the errors and the slow ones. You need it when you have too many traces to keep and the interesting ones go missing. Chapter 6 also gave the guideline for sampling at all, about 1,000 traces per second, so most small services can wait. There are two things to know before you start. The application has to send *every* trace, so Spring Boot's 10% default must go up to 100%. And the Collector has to keep up. In a 2023 test that kept raising the load on a 544-core cluster, tail sampling caught nearly all of the unusual requests at 1,000 requests per second and only 28% at 3,000 ([Zhang et al., "The Benefit of Hindsight," NSDI 2023](https://www.usenix.org/conference/nsdi23/presentation/zhang-lei)). The authors were presenting a competing design, so read that as a warning about capacity and not as a verdict.

**The OpenTelemetry Java agent.** We compared it with Spring's starter in Chapter 6. Look at it again if you have an old Java application you can't change, or if your company wants a similar no-code setup for services in several languages. The agent itself works only on the JVM; other languages have their own OpenTelemetry tools.

The rest fits in a table:

| Topic | You need it when... | Start here |
|---|---|---|
| Exemplars | you want to click from a spike in a graph to a trace that caused it | Prometheus with [`--enable-feature=exemplar-storage`](https://prometheus.io/docs/prometheus/latest/feature_flags/#exemplars-storage) |
| Slower burn-rate alerts | small, steady failures use up your budget unnoticed | the other two rows of the table in Chapter 8 |
| Kafka | a trace stops where a message is sent | `spring.kafka.template.observation-enabled` and `spring.kafka.listener.observation-enabled`, both off by default; a batch listener does not continue the trace of each message |
| Reactor and WebFlux | trace IDs vanish from logs in reactive code | `spring.reactor.context-propagation=auto` |
| Profiling | a trace says "two seconds inside this service" and you need to know which code | Java Flight Recorder, or [Grafana Pyroscope](https://grafana.com/docs/pyroscope/latest/configure-client/language-sdks/java/) to profile continuously |
| eBPF | you must observe a program you can't change, on Linux | [OpenTelemetry eBPF Instrumentation](https://opentelemetry.io/docs/zero-code/obi/), which has reached a stable 1.0 release |
| Virtual threads | you turn them on and the Tomcat thread graph stops explaining things | the `micrometer-java21` module; on Java 24 or later, [JEP 491](https://openjdk.org/jeps/491) removes nearly all cases where a virtual thread blocks the real thread under it |
| Native histograms | ordinary buckets cost too much or are too coarse | the [Prometheus guide to histograms](https://prometheus.io/docs/practices/histograms/) |
| OpenTelemetry metric names | you share dashboards with services that are not written with Spring | `management.observations.conventions=open-telemetry`, new in 4.2; it renames metrics, so your queries must change too |

You will also meet a debate about **wide events**: write one large event with rich context for each request, instead of separate metrics, logs and traces. Supporters like having everything in one place. Critics point to the cost ([one long discussion on Hacker News](https://news.ycombinator.com/item?id=46346796)), and to how hard it is to count accurately once events are sampled ([a comment in another](https://news.ycombinator.com/item?id=39531882)). You don't need to pick a side now. JSON logs with a trace ID and a few well-chosen fields already take you part of the way.

And if you only want a place to play, the `grafana/otel-lgtm` image puts a whole backend into one container. Its makers intend it for development, demos and testing. It receives metrics by push, so some of the names will differ from those in this book.

## Who runs the stack?

Our stack ran on a laptop, and nobody would have minded losing its data. In production, the monitoring system is itself a production system.

It needs storage, so somebody decides how long to keep things. Prometheus keeps 15 days unless told otherwise, and Loki keeps logs forever until you configure retention. It needs access control. Our Grafana lets every visitor in as an administrator, which is fine on localhost and reckless anywhere else. Logs and traces can contain customer data, so not everyone should read them. And it needs somebody to watch it, because a Prometheus that has stopped sends no alerts. The usual answer is a small independent check from outside.

Should you run all that yourself, or pay for a service? Running it yourself gives you control and no bill per gigabyte, and you pay with your team's time. One commenter calls self-hosted log analysis tools "exceedingly complex to set up and maintain" ([mleonhard, Hacker News, 2020](https://news.ycombinator.com/item?id=23136582)). A paid service gives you that time back, and the bill grows with your data. The right answer depends on your traffic, your people and your budget, and it may change. If your applications use open formats such as OpenTelemetry and Prometheus, changing your mind later costs less.

## What will age, and what won't

Our example ran on Spring Boot 4.2.1 in December 2026, and we checked the rest against the documentation of that time. Property names and image versions age quickly. Several tracing properties were renamed between 3.x and 4.0, for example, and Appendix B lists the important ones. When you upgrade, read the release notes and the configuration changelog on the [Spring Boot wiki](https://github.com/spring-projects/spring-boot/wiki). Then send one request, look for it in all three places, and check that your alerts still fire.

The questions age much more slowly. Is it alive? Are users being served? Since when has it been bad? Which request shows the problem? Who needs to know?

## Back to the first order

We began with a customer who had tried three times to buy coffee, and a health check that said `UP`. "Did I just pay for three bags, or for none?" We couldn't say. We couldn't answer any of our own questions either.

Suppose that customer had been one of the people in Chapter 9. *How many* others were there? 957 orders were refused. *Since when?* Payments slowed down at 12:43:21, and the first alert fired 32 seconds later. In production it might take a minute or two, which still beats waiting for a customer to write. *Where?* In the order service, in the line for a database connection. *Why?* Because one method kept its connection while it waited for a slow payment service, and now it doesn't.

And the three bags? Every order that failed in that incident was refused while it waited for a connection, before the payment service was called. So you can write back the same morning: you paid for none, we are sorry, and it works again.

The payment service will be slow again some day. No amount of observability prevents that. But next time you won't have to learn about it from a customer, and you won't have to guess. You will have a graph that shows when it started, a log line that names the error, a trace that shows where the time went, and a short page that tells you what to do first.

Go and send one request to your own service. See what you can find out about it.

# Appendix A. The Example's Files

The whole example is in a public repository: [github.com/giwankim/spring-boot-observability-example](https://github.com/giwankim/spring-boot-observability-example). To get it and start it:

```sh
git clone https://github.com/giwankim/spring-boot-observability-example.git
cd spring-boot-observability-example
./gradlew bootJar && docker compose up --build -d
```

Run every command in this book from that folder. Inside it, Gradle and Compose call the project `beanshop`, so that name appears in image names and in the log collector's configuration. The Gradle wrapper is included, and Grafana loads its data sources and the dashboard from files, so there is nothing to set up by hand.

To stop and remove all containers, run `docker compose down`. The metrics, logs, and traces collected so far are gone after that.

| In the repository | What it is | Chapter |
|---|---|---|
| `compose.yaml`, `Dockerfile` | the eight containers and how the two services are packaged | 1 |
| `order-service/build.gradle` | the dependencies | 3 |
| `order-service/src/main/resources/application.yaml` | the settings behind every signal | 2 to 6, 9 |
| `order-service/src/main/java/` | `OrderService`, `PaymentClient`, `ReceiptSender`, `ApiExceptionHandler`, and a few small classes | 5 to 7, 9 |
| `payment-service/` | the service that charges for orders, with the `/faults` endpoint | 1 |
| `observability/prometheus/` | what to scrape, and the alert rules | 3, 8 |
| `observability/alertmanager/` | where alerts go | 8 |
| `observability/alloy/`, `observability/loki/` | collecting and storing logs | 5 |
| `observability/tempo/` | storing traces | 6 |
| `observability/grafana/provisioning/` | the data sources and the links between them | 6 |
| `observability/grafana/dashboards/` | the Order Service dashboard | 4 |
| `scripts/` | `faults.sh` breaks payments, `load.sh` sends orders | 1, 4 |
| `patches/` | small changes to try out and take back | 6, 7, 9 |
| `runbooks/` | the runbook that the alerts refer to | 8 |
| `captures/` | the output and screenshots of our own runs | throughout |

To apply a patch, run `patch -p1 < patches/NAME.patch`; to take it out, `patch -R -p1 < patches/NAME.patch`. Rebuild with the start command after each step.

The example is for learning. Grafana lets anyone in as an administrator, Alloy can read the Docker socket, and the payment service has an endpoint that breaks it. Don't copy those settings to a real system.

# Appendix B. If You Are Not on Spring Boot 4.2

The ideas in this book do not depend on the version. The names do. Find your version in the table before you copy a dependency or a property from a chapter.

| Need | 3.x | 4.0 / 4.1 | 4.2 |
|---|---|---|---|
| Dependencies for tracing | Actuator, `micrometer-tracing-bridge-otel`, and `opentelemetry-exporter-otlp`, added by hand | `spring-boot-starter-opentelemetry` | same |
| Where traces are sent | `management.otlp.tracing.endpoint` | `management.opentelemetry.tracing.export.otlp.endpoint` (full path, ending in `/v1/traces`) | `management.opentelemetry.otlp.endpoint` (base URL), or the 4.0 name |
| Metrics pushed over OTLP | `management.otlp.metrics.export.url` | same | same, or the common endpoint above |
| Sampling | `management.tracing.sampling.probability` | same | same |
| Trace context for `@Async` | set a `ContextPropagatingTaskDecorator` | 4.0: same as 3.x; 4.1: `spring.task.execution.propagate-context=true` | `spring.task.execution.propagate-context=true` |
| Web starter | `spring-boot-starter-web` | `spring-boot-starter-webmvc` | same |
| HTTP client | inject `RestTemplateBuilder` or `RestClient.Builder` | add `spring-boot-starter-restclient`, inject `RestClient.Builder` | same |
| Liveness and readiness probes | automatic only on Kubernetes | on by default | on by default |
| Metric for requests in progress | present | present | off; `management.metrics.observations.include-active-long-task-timer=true` turns it on |

Structured logging, the `logging.structured.*` properties from Chapter 5, arrived in Spring Boot 3.4.

**What we ran.** In the 4.2 column, we ran the rows for dependencies, the common endpoint, sampling, `@Async`, the web starter, and the HTTP client. We did not run the other rows, or anything in the 3.x and 4.0 / 4.1 columns. Those come from the release notes and configuration changelogs on the [Spring Boot wiki](https://github.com/spring-projects/spring-boot/wiki), and the 3.x entry for the HTTP client from [an answer on Stack Overflow](https://stackoverflow.com/questions/77326592). After any change based on this table, send one request and look for its signal.

# References

Web pages were read in December 2026. Titles in Korean are given as published.

## Documentation and standards

- Grafana Labs. [Grafana dashboard best practices](https://grafana.com/docs/grafana/latest/dashboards/build-dashboards/best-practices/). Grafana documentation.
- Grafana Labs. [Java](https://grafana.com/docs/pyroscope/latest/configure-client/language-sdks/java/). Grafana Pyroscope documentation.
- Grafana Labs. [Label best practices](https://grafana.com/docs/loki/latest/get-started/labels/bp-labels/). Grafana Loki documentation.
- Grafana Labs. [Promtail agent](https://grafana.com/docs/loki/latest/send-data/promtail/). Grafana Loki documentation.
- Micrometer. [High Cardinality Tags Detector](https://docs.micrometer.io/micrometer/reference/concepts/high-cardinality-tags-detector.html). Micrometer 1.18 documentation.
- OpenJDK. [JEP 491: Synchronize Virtual Threads without Pinning](https://openjdk.org/jeps/491).
- OpenTelemetry. [OpenTelemetry eBPF Instrumentation](https://opentelemetry.io/docs/zero-code/obi/).
- OpenTelemetry. [Sampling](https://opentelemetry.io/docs/concepts/sampling/).
- OpenTelemetry. [Spring Boot starter](https://opentelemetry.io/docs/zero-code/java/spring-boot-starter/).
- OWASP. [Docker Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Docker_Security_Cheat_Sheet.html).
- OWASP. [Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html).
- Prometheus. [Alerting](https://prometheus.io/docs/practices/alerting/).
- Prometheus. [Alertmanager configuration](https://prometheus.io/docs/alerting/latest/configuration/).
- Prometheus. [Feature flags: exemplars storage](https://prometheus.io/docs/prometheus/latest/feature_flags/#exemplars-storage).
- Prometheus. [Histograms and summaries](https://prometheus.io/docs/practices/histograms/).
- Prometheus. [Instrumentation](https://prometheus.io/docs/practices/instrumentation/).
- Prometheus. [Query functions](https://prometheus.io/docs/prometheus/latest/querying/functions/).
- Prometheus. [Storage](https://prometheus.io/docs/prometheus/latest/storage/).
- Spring. [Spring Boot Reference: Observability](https://docs.spring.io/spring-boot/reference/actuator/observability.html), [Tracing](https://docs.spring.io/spring-boot/reference/actuator/tracing.html), [Endpoints](https://docs.spring.io/spring-boot/reference/actuator/endpoints.html), and [Task Execution and Scheduling](https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html). Version 4.2.1.
- Spring. [Spring Boot How-to Guides: Deploying to the Cloud](https://docs.spring.io/spring-boot/how-to/deployment/cloud.html). Version 4.2.1.
- Spring. [Spring Boot wiki: release notes and configuration changelogs](https://github.com/spring-projects/spring-boot/wiki).
- Spring. [Spring Framework Reference: Observability Support](https://docs.spring.io/spring-framework/reference/integration/observability.html) and [Error Responses](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html). Version 7.1.1.
- W3C. [Trace Context](https://www.w3.org/TR/trace-context/).

## Books, articles, and talks

- Cloudflare. [How Cloudflare runs Prometheus at scale](https://blog.cloudflare.com/how-cloudflare-runs-prometheus-at-scale/). 2023-03-03.
- computerphilosopher. [알림의 개수를 95.7% 절감하여 알림 피로를 개선한 이야기](https://velog.io/@skynet/%EC%95%8C%EB%A6%BC-%EA%B0%9C%EC%88%98%EB%A5%BC-95.7-%EC%A0%88%EA%B0%90%ED%95%98%EC%97%AC-%EC%95%8C%EB%A6%BC-%ED%94%BC%EB%A1%9C%EB%A5%BC-%EA%B0%9C%EC%84%A0%ED%95%9C-%EC%9D%B4%EC%95%BC%EA%B8%B0). velog, 2026-03-03. In Korean.
- duksoo.dev. [Liveness Probe가 서비스를 죽인 날](https://duksoo-tech-blog.pages.dev/kubernetes/liveness-probe-restart-loop-incident/). Undated. In Korean.
- 에덴 (Eden), Kakao Pay. [배포 직후 발생하는 응답 지연을 해결하기 위한 여정 (feat. JVM 웜업)](https://tech.kakaopay.com/post/jvm-warm-up/). 2026-02-25. In Korean.
- Ewaschuk, Rob. [Monitoring Distributed Systems](https://sre.google/sre-book/monitoring-distributed-systems/). *Site Reliability Engineering*, ch. 6, 2016.
- Gitsunmin. [식봄](https://gitsunmin.github.io/work/sikbom/). Undated. In Korean.
- Google. [Alerting on SLOs](https://sre.google/workbook/alerting-on-slos/). *The Site Reliability Workbook*, ch. 5, 2018.
- Grafana Labs. [The RED Method: How to Instrument Your Services](https://grafana.com/blog/2018/08/02/the-red-method-how-to-instrument-your-services/). 2018-08-02. Reports a talk by Tom Wilkie.
- Gregg, Brendan. [The USE Method](https://www.brendangregg.com/usemethod.html). Undated.
- Halbritter, Moritz. [OpenTelemetry with Spring Boot](https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/). Spring blog, 2025-11-18.
- Jeon, Jongho. [Article on percentile latency metrics in Spring Boot](https://medium.com/jongho-developer/spring-boot-meaningful-percentile-api-latency-metrics-58d1a78d91fb). Medium, 2021-03-25. In Korean.
- 정재우 (Jeong Jae-woo). [로그 모니터링 시스템 구축기 (feat. 장애 대응을 빠르게)](https://velog.io/@awfjol2008/%EB%A1%9C%EA%B7%B8-%EB%AA%A8%EB%8B%88%ED%84%B0%EB%A7%81-%EC%8B%9C%EC%8A%A4%ED%85%9C-%EA%B5%AC%EC%B6%95%EA%B8%B0). velog, 2025-10-28. In Korean.
- kh-coding. [AWS CloudWatch 과금](https://kh-coding.tistory.com/56). 2025-07-07. In Korean.
- 이경진 (Lee Kyung-jin), 11st. [Micrometer 객체 증가로 인한 메모리 이슈 회고](https://11st-tech.github.io/2025/05/29/maxdsc-memory-issue/). 2025-05-29. In Korean.
- 오민철 (Oh Min-cheol), Woowahan Bros. [도움이 될수도 있는 JVM memory leak 이야기](https://techblog.woowahan.com/2628/). 2019-05-24. In Korean.
- Srue. [Spring Boot Actuator로 운영 모니터링 구축하기](https://www.srue.kr/blog/spring-boot-actuator-monitoring). 2026-04-16. In Korean.
- Vardhan, Sri. [What I Learned From My First Production Incident](https://srivvs.com/insights/what-i-learned-from-my-first-incident). 2024-08-12.
- Woowahan Bros. [Actuator 안전하게 사용하기](https://techblog.woowahan.com/9232/). 2022-10-27. In Korean.
- Woowahan Bros SRE. [장애 대응의 성패를 가르는 First Action — 우아한형제들의 장애 관리 라이프사이클](https://techblog.woowahan.com/25189/). 2026-02-03. In Korean.

## Research papers

- Dean, J., and L. A. Barroso. [The Tail at Scale](https://doi.org/10.1145/2408776.2408794). *Communications of the ACM* 56(2), 74–80, 2013.
- Ghosh, S., M. Shetty, C. Bansal, and S. Nath. [How to Fight Production Incidents? An Empirical Study on a Large-scale Cloud Service](https://doi.org/10.1145/3542929.3563482). SoCC 2022, 126–141.
- Kalman, R. E. [Mathematical Description of Linear Dynamical Systems](https://doi.org/10.1137/0301010). *J. SIAM Series A: Control* 1(2), 152–192, 1963.
- Niedermaier, S., F. Koetter, A. Freymann, and S. Wagner. [On Observability and Monitoring of Distributed Systems – An Industry Interview Study](https://doi.org/10.1007/978-3-030-33702-5_3). ICSOC 2019, 36–52.
- Yang, T., et al. [Characterizing and Mitigating Anti-patterns of Alerts in Industrial Cloud Systems](https://doi.org/10.1109/DSN53405.2022.00047). DSN 2022, 393–401.
- Yuan, D., et al. [Simple Testing Can Prevent Most Critical Failures: An Analysis of Production Failures in Distributed Data-Intensive Systems](https://www.usenix.org/system/files/conference/osdi14/osdi14-paper-yuan.pdf). OSDI 2014.
- Zhang, L., Z. Xie, V. Anand, Y. Vigfusson, and J. Mace. [The Benefit of Hindsight: Tracing Edge-Cases in Distributed Systems](https://www.usenix.org/conference/nsdi23/presentation/zhang-lei). NSDI 2023, 321–339.

## Community discussions

- Clozel, Brian. [Comment on "\@Async annotation breaks Trace continuity"](https://github.com/spring-projects/spring-boot/issues/34622#issuecomment-2243465681). Spring Boot issue 34622, GitHub, 2024-07-22.
- engineerX. [Springboot micrometer: enable percentiles histogram](https://stackoverflow.com/questions/78917650). Stack Overflow, 2024-08-27.
- [Logging sucks](https://news.ycombinator.com/item?id=46346796). Discussion on Hacker News, 2025-12-21.
- mleonhard. [Comment on self-hosted log analysis tools](https://news.ycombinator.com/item?id=23136582). Hacker News, 2020-05-10.
- Prudvinath. [Spring Boot 3, RestTemplate: trace IDs are not propagated as expected](https://stackoverflow.com/questions/77326592). Stack Overflow, 2023-10-19.
- Weinkauff, Jan. [Missing exception log on /actuator/prometheus when returning 404](https://stackoverflow.com/questions/76941009). Stack Overflow, 2023-08-20.
- wiseguyeh. [Comment on wide events and metrics](https://news.ycombinator.com/item?id=39531882). Hacker News, 2024-02-27.
