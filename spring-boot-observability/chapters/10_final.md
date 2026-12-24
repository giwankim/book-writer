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

**Tail sampling.** Chapter 6 explained that sampling decides at the start of a request, before anyone knows whether it will fail. Tail sampling decides at the end, so it can keep the errors and the slow requests. You need it when you have too many traces to keep and the interesting ones go missing. OpenTelemetry suggests considering sampling from about 1,000 traces per second ([OpenTelemetry, "Sampling"](https://opentelemetry.io/docs/concepts/sampling/)), so most small services can wait. There are two things to know before you start. The application has to send *every* trace, so Spring Boot's 10% default must go up to 100%. And the Collector has to keep up. In a 2023 test that kept raising the load on a 544-core cluster, tail sampling caught nearly all of the unusual requests at 1,000 requests per second and only 28% at 3,000 ([Zhang et al., "The Benefit of Hindsight," NSDI 2023](https://www.usenix.org/conference/nsdi23/presentation/zhang-lei)). The authors were presenting a competing design, so read that as a warning about capacity and not as a verdict.

**The OpenTelemetry Java agent.** We compared it with Spring's starter in Chapter 6. Look at it again if you have an old Java application you can't change, or if your company wants a similar no-code setup for services in several languages. The Java agent itself works only on the JVM, and OpenTelemetry has separate tools for other languages. Choose one approach per service. Running both can record every request twice.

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
