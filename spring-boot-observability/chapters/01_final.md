# Chapter 1. The Order That Failed Quietly

On Monday morning a message is waiting in the support inbox of a small online coffee shop.

> Hi! I tried to buy the Ethiopian beans last night and got an error. I tried three times. Did I just pay for three bags, or for none?

You wrote the order service, so the message lands on your desk. You open the health check page, and it says `UP`. Nobody else has complained, but maybe nobody else bothered to write. You look for the logs and find that yesterday's deployment replaced the container, along with everything it had printed. By lunchtime you have a polite reply to the customer and nothing useful to put in it.

Think about what you would need to know before you could answer honestly. How many orders failed? Since when? Where did they fail: in your code, in the database, in the payment service? And why? The running application knew all of this last night. It just had no way to tell you.

## Nobody was told

This is an ordinary way to begin. Jeong Jae-woo, a Korean developer, wrote about running a live service for the first time: there were no alerts, the logs disappeared with every deployment, and it took more than 30 minutes on average to notice a problem and recover from it. One sentence from that post, in our translation, sums up the situation: "Unless a user reports it, the developers have no way of knowing that an outage has happened." ([정재우, velog, 2025](https://velog.io/@awfjol2008/%EB%A1%9C%EA%B7%B8-%EB%AA%A8%EB%8B%88%ED%84%B0%EB%A7%81-%EC%8B%9C%EC%8A%A4%ED%85%9C-%EA%B5%AC%EC%B6%95%EA%B8%B0))

Experienced teams get there late, too. When researchers interviewed 28 people in the industry about monitoring distributed systems, most of them said that limited time had made the work "iterative, often reactive" ([Niedermaier et al., "On Observability and Monitoring of Distributed Systems," 2019](https://doi.org/10.1007/978-3-030-33702-5_3)). In other words, something broke first, and then they added the tool that would have shown it.

A few words will come up constantly from here on. *Production* is the environment where real customers use your software, as opposed to your laptop or a test server. A *deployment* is the act of putting a new version there. Being *on-call* means that, for a day or a week, you are the person who gets contacted when production breaks, whatever the hour. If you have only written code so far, all three may sound like someone else's job. In many teams they become yours sooner than you expect, and this book is meant to get you ready before the phone rings.

## Follow one order

Let's build the coffee shop and look inside it. It has two Spring Boot services. The **order service** accepts an order, stores it, and asks the **payment service** to charge for it. Then it stores the result and sends the customer a receipt in the background. The receipt is only a line in the log, because we are here for the plumbing and not for the email.

An order starts as `PENDING` and ends as `PAID` or `DECLINED`. There are no prices, no stock, and no login. Around the two services runs a set of tools that collect what they report. You need Java 25 and Docker with Compose, and the files are listed in Appendix A. From the project folder, `beanshop/`, one command builds and starts everything:

```sh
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

That is a lot of unfamiliar names at once. Leave them alone for a few minutes and buy some coffee first.

```sh
curl -s -X POST localhost:8080/orders -H 'Content-Type: application/json' -d '{"customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD"}'
```

In our run, this came back with status 201:

```json
{"id":"ead0793c-9007-46b2-8b0a-bd540eb00a3d","customerId":"customer-1","item":"ethiopia-250g","quantity":1,"paymentMethod":"CARD","status":"PAID"}
```

From the outside, that is the whole story. One request went in and one answer came out. Inside, the order left three kinds of evidence behind. Let's collect them.

### A number that moved

The order service keeps count of the orders it finishes. You can ask for the current value:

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
