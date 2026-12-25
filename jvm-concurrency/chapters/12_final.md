# Chapter 12. Concurrency in a Spring Boot Service

On December 13, 2026, a Spring Boot service in production stopped answering. The JVM was still running, and CPU usage was about 0.13%. PostgreSQL was healthy. Clients could open TCP connections to the HTTP port, but no response ever came back, and the application log showed nothing unusual.

The report was added to an open Spring Boot issue, number 51463, by a user named cdesmetz. The service ran Spring Boot 4.2.0 on JDK 25, with virtual threads turned on. This was its second freeze. The author switched virtual threads off, restarted the container, and was careful about what that proved: "I cannot confirm the exact root cause or whether it originates in Spring Boot or the JVM."

We'll come back to that issue, because it affects how you should roll out virtual threads. It also sets the subject of this chapter. In a real service, the threads sit inside a web server, next to a connection pool, underneath a transaction manager. Each of those has its own rules about waiting. So far Nightjar has lived in small programs with one `main` method. Now it becomes a Spring Boot 4.2 application in Kotlin, with an H2 database, and we'll see which of our habits survive.

## What the Switch Changes

Spring Boot turns on virtual threads with one property. Here is Nightjar's configuration, trimmed to the lines that matter for this chapter.

```yaml
# application.yaml
spring:
  main:
    keep-alive: true
  threads:
    virtual:
      enabled: true
  datasource:
    hikari:
      maximum-pool-size: 10
```

With the property set, Tomcat handles each request on its own virtual thread, and Spring's default task executor starts a virtual thread for each task. Your controllers and services stay as they were.

The stay page is a good test, because it spends its time waiting. To make the effect visible, we limit Tomcat to 10 threads and send 50 requests at the same moment, first with the switch off and then with it on.

```text
spring.threads.virtual.enabled=false
  handler thread: virtual=false name=http-nio-auto-5-exec-2
  50 requests at once: 2072 ms
  suspending endpoint: 200
spring.threads.virtual.enabled=true
  handler thread: virtual=true name=tomcat-handler-1
  50 requests at once: 423 ms
  suspending endpoint: 200
```

The first number is the arithmetic from Chapter 1. Ten threads serve ten pages at a time, each page takes about 400 ms, and 50 pages make five rounds. With virtual threads there are no rounds, so all 50 finish in about the time of one page. A single page is no faster than before. These timings come from one run on one laptop. (The `200` is a status code from a second endpoint that we'll use later in the chapter.)

Notice that `server.tomcat.threads.max=10` was set in both runs. In the second run it did nothing. The Spring Boot reference says so: "If virtual threads are enabled, properties which configure thread pools don't have an effect anymore." If that setting was protecting something in your service, the protection is gone, which is the problem we met in Chapter 7.

Two smaller settings go along with the switch. Virtual threads are always daemon threads, and a JVM exits when only daemon threads are left. An application whose work all happens in scheduled tasks could therefore start up and then quit. Setting `spring.main.keep-alive` to `true` prevents that. The other setting concerns Spring's own task executor, used by `@Async` methods among others. In virtual-thread mode it has no limit by default, and `spring.task.execution.simple.concurrency-limit` gives it one. That limit covers the executor's tasks. It doesn't cover web requests.

## Before You Turn It On

Three checks are worth doing before the property goes to production.

Look at the JDK first. Spring Boot allows virtual threads from Java 21, but its reference adds: "For the best experience, Java 24 or later is strongly recommended." As we saw in Chapter 6, JDK 24 removed most of the pinning that made `synchronized` dangerous, and JDK 25 is the first LTS release with that change.

Next, count the processors your container really has. The number of carrier threads follows the number of available processors, so a container limited to two CPUs has two carriers. If something holds both of them, no other virtual thread can run.

That brings us back to issue 51463. Several people have reported freezes there, on JDK 25 with Spring Boot 4.x. The reports have some things in common: few carriers, an application packaged as a single executable jar, and threads that were loading classes or resources when everything stopped. In September a Spring Boot maintainer reproduced the hang, and then reproduced it again with an ordinary single jar that didn't use Boot's own jar loader. A restricted processor count combined with virtual threads, he wrote, "suggests that the problem's at least related to the capacity of the fork-join pool," meaning the pool that supplies the carriers.

Participants have proposed explanations and patches. As of December 25, 2026, however, the issue is open and no root cause has been confirmed. Treat it as an unsolved problem. Most of the known reports share those conditions, and moving past JDK 21 hasn't ruled it out.

What do we do with a risk like that? The practical answer is the third check: make sure you can go back. Roll the property out to one instance before the rest, keep it easy to flip, and know in advance what you'd collect if the instance froze. Chapter 13 covers the last part.

## A Connection Is the Scarce Thing

Once threads are cheap, the database connection is usually the scarcest thing a request touches. Nightjar has ten of them. How long should one booking keep one?

Here is a version that keeps it far too long. It opens a transaction, checks for a room, and then calls the supplier cobalt for a price.

```kotlin
// NaiveBookingService.kt
@Transactional
fun bookHoldingConnection(hotelId: String, guest: String): Long {
    if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
    val quote = cobalt.quote(hotelId)
    takeRoom(hotelId)
    return jdbc.insertBooking(hotelId, guest, quote.cents())
}
```

The code reads naturally, and it works for a single user. But the transaction takes a connection from the pool at the start and gives it back at the end. During the 400 ms that cobalt needs, that connection does nothing.

To see the cost, we shrink the pool to five connections and set the connection timeout to 250 ms. The hotel gets 100 rooms, so nobody can fail for lack of a room. Then 40 guests book at once. The second line shows the same load with the supplier call moved in front of the transaction.

```text
remote call inside the transaction: booked=5 busy=35 other=0, 527 ms
remote call before the transaction: booked=40 busy=0 other=0, 407 ms
```

In the first run, five guests take the five connections and hold them for 400 ms. The other 35 give up after 250 ms. In the second run all 40 guests wait for cobalt without holding anything, and then take turns on five connections for two quick SQL statements each. The pool, the supplier, and the number of guests were the same. Only the order of the work changed.

Nightjar's controller uses the second order.

```kotlin
// StayController.kt
// ...
// slow, so it finishes before the transaction starts
val quote = suppliers.cobaltQuote(hotelId)
return mapOf("bookingId" to bookings.book(hotelId, guest, quote.cents()))
```

When you review a service, look for `@Transactional` methods that call another system, publish a message, or upload a file. Anything slow that doesn't need the transaction belongs outside it.

### Sizing the Pool

When the pool runs dry, the tempting fix is a bigger pool. The HikariCP project argues against that: "You want a small pool, saturated with threads waiting for connections." A database server has a limited number of cores and disks, and extra connections mostly compete for them. The project's wiki offers a formula, `connections = ((core_count * 2) + effective_spindle_count)`, where the core count is the database server's. It came from the PostgreSQL project, and the text quoted in the wiki admits that nobody had analyzed how well it works with SSDs. Use it to pick the first value for a load test, then trust the test.

The connection timeout deserves equal attention. HikariCP's default is 30 seconds. With virtual threads, thousands of requests can stand in that line, and a user who has been waiting for 30 seconds has probably left. A shorter timeout turns a long silent queue into a quick, clear answer. Nightjar's controller turns that failure into a 503 response with the body `{"error":"BUSY"}`.

One more rule keeps the pool from locking up. Don't ask for a second connection while holding the first. With a pool of ten, if ten requests each hold one connection and each want another, all ten wait, until the connection timeout ends it, for a connection that none of them will return. This is the deadlock from Chapter 3 with connections in place of locks. A limited thread pool at least put a ceiling on how many requests could compete. Virtual threads take that ceiling away.

## The Last Room, for Real

In Chapter 3 we fixed the last-room bug with a lock around an in-memory counter. In the real service the count lives in the `hotel` table. An obvious port of that fix is to put the lock on the booking method and let Spring manage the transaction.

```kotlin
// NaiveBookingService.kt
@Transactional
@Synchronized
fun bookSynchronized(
    hotelId: String, guest: String, priceCents: Int,
): Long {
    if (roomsLeft(hotelId) == 0) throw SoldOutException(hotelId)
    takeRoom(hotelId)
    return jdbc.insertBooking(hotelId, guest, priceCents)
}
```

Only one thread at a time can be inside this method, so the check and the update can't interleave. Yet when eight guests compete for one room, over 2,000 rounds, some rounds sell it more than once.

```text
2000 rounds, 8 guests, 1 room
  @Synchronized + @Transactional: 4 rounds oversold
  conditional update:             0 rounds oversold
```

To see why, we need to know where the transaction is. Spring implements `@Transactional` with a **proxy**, an object that stands in front of your bean and receives the call first. The proxy begins the transaction, calls your method, and commits after your method returns. The lock belongs to the method, so it is released before the commit.

```mermaid
sequenceDiagram
  participant A as ana
  participant DB as Database
  participant B as ben
  A->>DB: begin
  B->>DB: begin
  Note over A: takes the lock
  A->>DB: read 1, write 0, insert
  Note over A: releases the lock
  Note over B: takes the lock
  B->>DB: read
  DB-->>B: still 1 room
  A->>DB: commit
  Note over B: sells the room again
```
Figure 1. The gap between releasing the lock and committing

Between those two moments, ana's change is written but not committed. Ben takes the lock, reads the table, and still sees one room. The gap is short, which is why it showed up in only four rounds out of 2,000. A bug this rare will pass your tests and reach your customers.

You could widen the lock so that it surrounds the proxy call, and that would close this gap. It would still fail as soon as you run a second copy of the service, because each JVM has its own lock. The rule about rooms has to live in the one place every copy shares, and that is the database.

```kotlin
// BookingService.kt
@Transactional
fun book(hotelId: String, guest: String, priceCents: Int): Long {
    val updated = jdbc
        .sql("update hotel set rooms_left = rooms_left - 1 where id = ? and rooms_left > 0")
        .param(hotelId)
        .update()
    if (updated == 0) throw SoldOutException(hotelId)
    return jdbc.insertBooking(hotelId, guest, priceCents)
}
```

The check and the change are now one SQL statement. The database lets one transaction at a time change the row. The second guest's update waits for the first to commit, checks the condition again, and finds no room. It reports zero updated rows, and we translate that into a sold-out error. This is the compare-and-set idea from Chapter 3, carried out by the database. The method needs no lock in our code, and it stays correct with any number of service instances.

We ran this on H2. Databases differ in locking details and isolation levels, and we haven't tested others or their drivers here, so repeat an experiment like this one on the database you use.

## Limiting Calls to a Supplier

The connection pool limits database work. Nothing limits calls to cobalt, which accepts only ten at a time. In Chapter 7 we guarded it with a `Semaphore`. Spring Framework 7 has an annotation for the same job.

```kotlin
// SupplierGateway.kt
@Component
class SupplierGateway {
    private val cobalt =
        FakeSupplier.cobaltLimited(10, Duration.ofMillis(50))

    @ConcurrencyLimit(10)
    fun cobaltQuote(hotelId: String): Quote = cobalt.quote(hotelId)
    // ...
}
```

The annotation takes effect once `@EnableResilientMethods` is present on a configuration class. We shorten cobalt's latency to 50 ms, as in Chapter 7, and call the gateway from 200 virtual threads.

```text
200 calls: 1135 ms, CallStats[started=200, completed=200,
    interrupted=0, rejected=0, maxConcurrent=10]
```

No call was rejected, and cobalt never saw more than ten at once. Twenty groups of ten at 50 ms each explain the total of roughly a second. By default, callers beyond the tenth wait for as long as it takes, which Chapter 7 warned about. Setting the annotation's `policy` to `REJECT` turns them away at once, and Spring Framework 7.1.1 added an `accessTimeout` attribute that gives the wait a time limit. Remember also that the limit applies to one JVM. Three instances with a limit of ten can send cobalt thirty calls.

## Coroutines Meet Transactions

Spring MVC also accepts controller methods marked `suspend`. Nightjar has one, `GET /stays/{hotelId}/suspending`, and it returns the same page. Underneath, though, the clients still block, and a `suspend` keyword doesn't change that. The service moves each blocking call to a suitable dispatcher with `runInterruptible(Dispatchers.IO)`, as in Chapters 9 and 10.

Transactions need more care. What happens if you put `@Transactional` on a suspending function that talks to JDBC? It compiles, and it starts without a warning. To find out what it does, we wrote the same body twice. This is the suspending version.

```kotlin
// SuspendTransactionProbe.kt
@Transactional
suspend fun suspending() {
    note("before insert")
    jdbc.insertBooking("h-42", "ana", 12900)
    delay(200)
    note("after delay")
    error("something failed after the insert")
}
```

`note` prints whether a transaction is active on the current thread. The other version is an ordinary function that uses `Thread.sleep(200)` where this one uses `delay`. In both, the exception at the end should undo the insert. We also turned on the transaction manager's log and, during the wait, counted the rows from another connection. The ordinary function behaves as you'd hope.

```text
@Transactional fun
  [log] Creating new transaction
  before insert: transaction active=true on caller
  another connection sees 0 row(s) during the wait
  after sleep: transaction active=true on caller
  [log] Initiating transaction rollback
  caller got: something failed after the insert
  rows left afterwards: 0
```

The transaction opens, the body runs inside it, and the exception causes a rollback. Nobody else ever sees the row. Now read the suspending version, and watch where the commit appears.

```text
@Transactional suspend fun
  [log] Creating new transaction
  [log] Initiating transaction commit
  before insert: transaction active=false on caller @coroutine#2
  another connection sees 1 row(s) during the wait
  after delay: transaction active=false on caller @coroutine#2
  caller got: something failed after the insert
  rows left afterwards: 1
```

The commit comes before the first line of the body. The transaction opened, found nothing to do, and closed. Then the body ran with no transaction at all. Its insert was saved on its own, visible to everyone during the delay. When the function failed, the caller got the exception, but there was nothing left to roll back. The booking stayed in the table.

The order in the log explains it. The proxy treats a method call as finished when it returns. For a suspending function, Spring's call returns at once with an object that represents work still to be done, and the body starts later, when the calling coroutine picks that work up. By then the JDBC transaction manager has seen a normal return and committed. A stack trace printed from inside such a body agrees: the transaction code isn't on it.

This is the most dangerous result in the chapter, because nothing looks wrong. The happy path saves the right rows. The annotation is right there in the code review. You find out when something fails halfway through, and a room has been taken without a booking.

We observed this with Spring Boot 4.2.1, Spring Framework 7.1.1, H2, and the JDBC transaction manager. The exact moment of the commit depends on your dependencies. Nightjar includes `kotlinx-coroutines-reactor`, the module Spring needs for `suspend` controllers. When we removed it, the body did start inside the transaction, and the commit came at the first suspension, the `delay`. The result was the same: the exception came too late, and the row stayed. Spring documents coroutine transactions for its reactive transaction managers, which work with drivers such as R2DBC. We didn't test those.

### The Safe Shape

Keep the transaction in an ordinary blocking function, and move that whole function to a dispatcher. `BookingService.book` is already such a function, so the suspending side needs only a thin wrapper.

```kotlin
@Service
class SuspendingBookings(private val bookings: BookingService) {
    suspend fun book(
        hotelId: String, guest: String, priceCents: Int,
    ): Long = withContext(Dispatchers.IO) {
        bookings.book(hotelId, guest, priceCents)
    }
}
```

The `suspend` function has no `@Transactional`, and the `@Transactional` function has no `suspend`. The transaction begins, runs, and ends on one thread, inside one blocking call. When we send the failing blocking body from the experiment through the same kind of wrapper, the order is right again. The log shows the transaction being created, the body reports an active transaction before and after the wait, and then comes the rollback. No row is left behind.

The two functions are also in two separate classes, and that matters: the call has to pass through the proxy in front of `BookingService` for the annotation to do anything.

One detail follows from Chapter 10. `withContext` doesn't interrupt a blocking call. When we cancel the calling coroutine in the middle of such a transaction, the transaction still commits, and the caller sees a cancellation. So a canceled booking request may have booked the room. If that matters to your users, let the client check the booking afterward instead of assuming that canceled means undone.

### Keeping the Request ID in the Logs

Many services put a request ID in the logging library's MDC, a per-thread map whose values appear on each log line. A coroutine can continue on a different thread, where that map is empty or belongs to someone else. The `kotlinx-coroutines-slf4j` module provides `MDCContext()`, a context element that you add when starting or switching a coroutine, and which restores the captured map each time the coroutine resumes. If you use Spring's tracing, `PropagationContextElement` does the corresponding job for the trace ID. The Spring Framework reference warns that without it "the current "traceId" will not be automatically prepended to logged statements from coroutines."

## Three Failures, One Question

We broke Nightjar three ways in this chapter. Each failure gets clearer if you ask what the code was holding while it waited.

The first booking method held a database connection while it waited for a supplier, so 35 guests were turned away from a hotel with rooms to spare. The second had already let go of its lock while the commit was still pending, so two guests got one room. The third held no transaction at all while it waited, though the annotation above it said otherwise, so a failed booking stayed in the database.

For any slow line in a service method, you can write the same kind of sentence: "While this waits, we are holding ..." If the list has a connection or a lock in it, move the line. If you expected a transaction in the list and can't say why it's there, test it the way we did, by making the method fail after its first write.

### Key Points

- `spring.threads.virtual.enabled` lets more requests wait at once. It also disables thread pool settings that may have been protecting something.
- Turn it on gradually, on JDK 24 or later, with a way back. Spring Boot issue 51463 is open, with no confirmed root cause as of December 25, 2026.
- Finish remote calls before a transaction starts.
- Guard the last room with a conditional update in the database. A JVM lock is released before the commit and doesn't reach other instances.
- With JDBC, don't put `@Transactional` on a `suspend` function. Call an ordinary `@Transactional` function from `withContext`.
