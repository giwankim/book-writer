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
  host = "unix:///var/run/docker.sock"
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

Remember that label. Loki doesn't build an index over the full text of your logs. It groups lines into streams by their labels, and `service_name` is the only one we set. Everything else stays inside the line. Resist adding more, and above all never turn a trace ID or an order ID into a label. Chapter 7 shows what happens when a label can take endless values.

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

In our order service, the exception travels up to one place, which does two things:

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
