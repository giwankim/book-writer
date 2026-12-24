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

Put the switch back with `docker compose up -d order-service`, and let's look at a healthy order. Copy the `traceId` from its log line, open Grafana, go to **Explore**, choose the **Tempo** data source, and paste the ID in.

This is the order we follow in this section, with the times rounded from the data stored in Tempo:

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
Figure 1. Two places where an order leaves its thread. At each one, something has to carry the trace context across.

Each arrow in Figure 1 can break. Let's break them.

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

For Spring Boot's own executor, one property fixes it:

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

With the decorator, the ID came back. `ContextPropagatingTaskDecorator` is a Spring class, in `org.springframework.core.task.support`. Alternatively, build your executor from Boot's injected `ThreadPoolTaskExecutorBuilder`, which applies the property for you.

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

The first line, from the payment service, holds the real cause, and it has no trace ID. If you search by the order's ID, you find the order service complaining but not the exception behind it.

The `logger` field tells us why. The line was written by Tomcat, after the exception had passed through all of Spring. By then the request's span is no longer active. The Spring Framework documentation says as much: error handling in the servlet container typically happens "at a lower level and won't have any active observation or span" ([Spring Framework Reference, "Observability Support"](https://docs.spring.io/spring-framework/reference/integration/observability.html)).

The second line shows the cure. The order service has a `@RestControllerAdvice` class that catches the exception while the request is still inside Spring:

```java
@ExceptionHandler(RestClientException.class)
ProblemDetail paymentFailed(RestClientException ex) {
    log.error("Payment call failed", ex);
    return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Payment is not available");
}
```

Whatever is logged there still has its ID. In a real service, add a last handler for `Exception` that logs the error and returns a 500, so that an unexpected failure is caught in the same way. Let that class extend Spring's `ResponseEntityExceptionHandler`, which [already handles Spring MVC's own exceptions](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html) with their proper status codes. Otherwise your last handler catches those too, and ordinary 404s and 400s turn into 500s. We have not run that variant here. Our payment service goes without one so that you can see the difference. Run `./scripts/faults.sh 0 0 0` before you move on.

## An ID without a trace

Suppose every arrow works. You copy a trace ID from an error line, paste it into Tempo, and get nothing. What broke this time?

Probably nothing. Storing every trace of a busy service can be a lot of data, so systems keep only some of them. This is called **sampling**, and Spring Boot does it unless told otherwise: "By default, Spring Boot samples only 10% of requests to prevent overwhelming the trace backend" ([Spring Boot Reference, "Tracing"](https://docs.spring.io/spring-boot/reference/actuator/tracing.html)).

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

If you search for "Spring Boot OpenTelemetry", you soon meet two official recommendations that disagree. They deserve an honest half page, because mixing them causes real trouble.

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
