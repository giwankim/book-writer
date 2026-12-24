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

(As before, `/faults` exists only to teach. A real service must not have it.)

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

One Korean developer describes what happened when their team did exactly that. The team added checks for the database and Redis to the `/health` endpoint, which was also the liveness probe. The next day, a routine replacement of two machines turned into a restart loop, and users saw intermittent server errors for about 15 minutes. The post opens with a sentence worth remembering (our translation): "A liveness probe exists to revive dead pods. Configured wrongly, it becomes a tool that kills healthy ones." ([duksoo.dev](https://duksoo-tech-blog.pages.dev/kubernetes/liveness-probe-restart-loop-incident/))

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
