# Chapter 1. Where Does the Second Go?

Imagine you've just joined the team behind Nightjar, a small hotel-booking service. Guests search for a city, open a hotel, and book a room. The code is tidy and the tests pass. On your second day, your lead hands you a ticket with one line in it: "The hotel page takes a second to load. Can you make it faster?"

You open the page for the Harbor Lane Hotel in Lisbon, and there it is. You click, you wait about a second, and the page appears. Nothing is broken. There's no error in the log and no alarm on the dashboard. The page is slow in the same way every time, for every guest.

Before we change anything, we should find out where that second goes. The answer will decide which tools in this book can help and which can't.

## Nightjar and its stay page

Nightjar is the example we'll use from here to the last chapter, so let's get to know it. The page on your ticket is called the **stay page**. It shows one hotel: its name and city, its review score, and the best price Nightjar can find for a night there.

Nightjar doesn't own rooms or set prices. It asks other companies, called suppliers, what they would charge for the hotel, and it shows the cheapest answer. There are three of them: `aurora`, `birch`, and `cobalt`. To build one stay page, the service makes five calls.

| Call | What it returns | How long it takes |
|---|---|---|
| catalog | the hotel's name and city | 80 ms |
| reviews | the average score, 4.6 | 120 ms |
| aurora | a quote of $149 | 150 ms |
| birch | a quote of $139 | 250 ms |
| cobalt | a quote of $129 | 400 ms |

In a real company these would be network calls to other machines, and their timing would change from one minute to the next. In our example they're small fakes that run inside the same program and wait for a fixed time before answering. That keeps the numbers steady, so when a number changes we know our code caused it.

Notice one detail in the table, because it will follow us through the book. The cheapest supplier is also the slowest. Whenever we're tempted to stop waiting for `cobalt`, a guest pays ten dollars more.

Here is the code that loads the page. Hotels have short ids, and Harbor Lane is `h-42`.

```java
// SequentialStayPage.java
StayPage load(String hotelId) throws Exception {
    Hotel hotel = logged("catalog", () -> catalog.find(hotelId));
    int score = logged("reviews", () -> reviews.scoreTenths(hotelId));
    List<Quote> quotes = new ArrayList<>();
    for (FakeSupplier supplier : suppliers) {
        quotes.add(logged(supplier.name(), () -> supplier.quote(hotelId)));
    }
    return new StayPage(hotel, score, quotes);
}
```

This is code most of us would write on the first try. It asks for the hotel, then the score, then a quote from each supplier in turn. The `logged` helper runs a call and prints when it started and when it finished. When we run it, we get this:

```text
catalog      9 ->    94 ms
reviews    103 ->   224 ms
aurora     225 ->   381 ms
birch      381 ->   633 ms
cobalt     634 ->  1034 ms
stay page: 1028 ms
best: Quote[supplier=cobalt, hotelId=h-42, cents=12900]
```

This is one run on one laptop, like every timing in this book. Look at the shape more than the exact figures. Each call starts just after the previous one ends, and the five waits add up to the second on your ticket. Prices are stored in cents, so `12900` is the $129 quote.

## Most of that second is waiting

What was the computer doing during those 1,028 ms? Almost nothing. It sent a question, then sat until the answer came back, then sent the next question. Putting five small results together takes the processor next to no time.

It helps to put a name on the two kinds of work a program does. **CPU work** keeps a processor core busy: resizing an image, compressing a file, sorting a large list. A faster processor finishes it sooner. **Waiting**, often called I/O, is time spent until something outside the program answers: a database, another service, a disk. A faster processor makes no difference to it at all.

Typical backend code is mostly waiting, with short bursts of CPU work in between to parse a request or build a response. The stay page is an extreme case, but many of the endpoints you've written probably have the same outline. If you know which kind of work you're looking at, you already know a lot about which fix can help.

For the stay page, the fix is easy to see. Nothing in the code needs the catalog's answer before it can ask for the reviews. No supplier needs to hear from another supplier first. The calls stand in line because we wrote them on separate lines.

```mermaid
gantt
    dateFormat x
    axisFormat %s.%L
    tickInterval 200millisecond
    section One by one
    catalog   :a1, 0, 80ms
    reviews   :a2, 80, 120ms
    aurora    :a3, 200, 150ms
    birch     :a4, 350, 250ms
    cobalt    :a5, 600, 400ms
    section Together
    catalog   :b1, 0, 80ms
    reviews   :b2, 0, 120ms
    aurora    :b3, 0, 150ms
    birch     :b4, 0, 250ms
    cobalt    :b5, 0, 400ms
```
Figure 1. The same five calls, one by one and all together (time in seconds)

If we send all five questions at the start, we wait only as long as the slowest answer. That's `cobalt`, at 400 ms. The page would go from about 1,000 ms to about 400 ms, and no supplier would have to become any faster.

## Concurrency and parallelism

Two words get mixed up at this point, and it's worth separating them early.

**Concurrency** means that several pieces of work are in progress during the same period of time. **Parallelism** means that several pieces of work are being carried out at the same instant, which requires more than one processor core.

Think of one cook making dinner. The rice is boiling, the vegetables are roasting, and the cook is stirring a sauce. Three dishes are in progress, so the dinner is concurrent, even though there's only one pair of hands. Now put a second cook in the kitchen to chop onions while the first one stirs. Two people are working at the same moment, and that part is parallel.

The rice and the vegetables are like our five calls. They need time, but they don't need the cook's hands. This is why a single core can have thousands of waiting calls in progress. Chopping is like CPU work, and there the number of cooks sets the limit.

Backend services need both, but the ratio is lopsided. Most of what we'll do in this book is concurrency for the sake of waiting well. Parallelism for CPU work appears in a few places, and we'll say so when it does.

## Two meanings of "faster"

Your ticket said "make it faster." In a server, that phrase can mean two different things, and they often need different fixes. We'll use three terms with care from now on.

**Latency** is how long one piece of work takes once it has started. The stay page's latency is about 1,000 ms today. If we ask the suppliers together, it drops to about 400 ms.

**Throughput** is how much work the whole system finishes in a period of time, usually written as requests per second. It describes the server, not any single request.

**Response time** is what the guest experiences: the time from sending a request to receiving the answer. It includes the latency of the work, plus any time the request spent waiting in line before anyone started on it. People often use latency and response time as synonyms. We'll keep them apart, because the time in line turns out to be where many slow services lose their guests.

A coffee shop shows all three. Making a cappuccino takes three minutes, and that's latency. The shop serves forty cups an hour, and that's throughput. You arrive at 8:30, stand in line for ten minutes, and then wait three more for your cup. Your response time is thirteen minutes, and a faster milk steamer would barely change your morning.

So there are two separate jobs hiding in the ticket. One is to split a single request so that its parts wait at the same time, which lowers latency. The other is to let more requests be in progress at once, which raises throughput and shortens the line. The first helps a guest even at four in the morning when the site is empty. The second matters when many guests arrive together.

## Counting the line

Let's watch the second problem happen. In our next program, 100 requests arrive at the same moment, and each one waits 100 ms for something slow. First we give the server ten workers, meaning that ten requests can be in progress at a time and the rest stand in line. Then we give it a hundred. How the workers are created is a story for Chapter 4. Here we care only about how many there are.

```java
// WaitingRoom.java
requests.add(pool.submit(() -> {
    Thread.sleep(100);
    return Console.millisSince(arrival); // includes time spent in line
}));
```

Every request does the same thing, and it reports the time since it arrived rather than the time since a worker picked it up. In other words, it reports response time.

```text
 10 workers: first 113 ms, middle 625 ms, last 1049 ms, about 95 requests/s
100 workers: first 105 ms, middle 106 ms, last 107 ms, about 926 requests/s
```

The latency of the work is 100 ms in both runs. With ten workers, though, the last guest waits more than a second, and nine tenths of that is spent in line. If you measured only the work itself, you would see a healthy 100 ms and wonder why people were complaining.

You could have predicted these numbers with a pencil. One worker finishes a request every 100 ms, which is ten per second. Ten workers finish a hundred per second. That relationship has a name, **Little's law**, after John Little, who published a proof in 1961. Looking back fifty years later, he put it like this:

> "Little's Law says that the average number of items in a queuing system, denoted L, equals the average arrival rate of items to the system, λ, multiplied by the average waiting time of an item in the system, W." — John D. C. Little, 2011

For a server that keeps up with its traffic, we can read it this way: the average number of requests in progress equals the requests per second multiplied by the average time each one takes. Suppose a service receives 1,000 requests per second and each takes 200 ms. Then 1,000 × 0.2 = 200 requests are in progress on average. If that service has only fifty workers, it can finish 50 ÷ 0.2 = 250 requests per second. Every second, the other 750 join a line that grows for as long as the traffic lasts.

This is probably the most useful piece of arithmetic in backend work. Take two numbers from your dashboard, multiply them, and you know roughly how much must be in progress at once. We'll come back to it when we size a thread pool, when we remove the pool, and when we meet the limits of a database.

One caution goes with it. Little's law speaks about averages. It can't tell you the peak, and it can't tell you your **p99**, the response time that 99 percent of requests stay under. A service with a comfortable average can still have a bad minute.

## What more workers can't fix

If a hundred workers are better than ten, why not a thousand, or a million? There are two reasons, and the first is that some work can't be split.

Look at the stay page again. With all five calls running together, it takes 400 ms, because `cobalt` takes 400 ms. A hundred more workers won't move that number, since no part of the page is left standing in line. And if the suppliers needed something from the catalog before they could answer, we would have to wait 80 ms for the catalog first and 400 ms after it. The longest chain of steps that depend on each other is the floor.

CPU work has a similar floor, usually called Amdahl's law. Suppose 5 percent of a job has to be done one step at a time and the other 95 percent can be spread across processors. In the form Neil Gunther gives (2008), the speedup on *p* processors is p ÷ (1 + 0.05 × (p − 1)). Ten processors make the job about 7 times faster. A hundred make it about 17 times faster. However many you add, you never pass 20, because that stubborn 5 percent is still there.

The second reason is that helpers get in each other's way. They wait for the same lock, or they spend time keeping each other's data up to date. Waiting for a lock is already covered by the stubborn 5 percent. Gunther's own model adds a term for the second cost, and past some point the curve bends downward: adding more makes the total output fall.

So when somebody hands you a slow request, sort it before you reach for a tool. If its time goes into waits that don't depend on each other, split it. If each request is fine but they pile up in line, let more of them be in progress. If the time is one long wait or one long calculation, concurrency won't help. You'll have to make that step itself cheaper, cache its answer, or stop doing it.

## What concurrency costs

The stay page looks like an easy win, and it is. We'll get it down to about 400 ms in Chapter 4. The rest of the book exists because the win comes with new obligations. When the five calls ran one after another, a lot of things were simple without our noticing.

The first is state. Code that runs one step at a time can read a value, think about it, and write it back. When two requests do that to the same value at once, one of them may be working from old news.

The second is limits. Ten workers can never send more than ten calls to a supplier at a time. Nobody designed that as protection for the supplier, but it worked as one. Once waiting becomes cheap and we allow thousands of requests in progress, something else has to say "enough."

The third is failure. In the sequential version, if `birch` throws an exception, `load` stops there and `cobalt` is never called. In the concurrent version, `cobalt` is already running when `birch` fails. Does anyone tell it to stop?

Cancellation is the same question asked by the guest. Someone closes the browser tab, or we decide that 300 ms is all the time we have. The work that is still going needs an owner who can end it.

We'll turn these into four questions and ask them of every tool we meet:

1. **What waits?** Is this work waiting for something or using the CPU, and which parts can wait at the same time?
2. **What's shared?** Which data can two threads touch at once, and what protects it?
3. **What's scarce?** Which resource runs out first, and where is the limit enforced?
4. **Who cleans up?** When something fails or takes too long, who stops the rest?

You don't need to know any library to use this list. Try it on the stay page. Five calls wait, and they don't depend on each other. They share nothing, because each returns its own result. What's scarce is probably the suppliers' patience, though we haven't measured it. And nobody cleans up, because so far there has been nothing to clean.

The second question deserves the first look, since getting it wrong produces bad data instead of slow pages. Nightjar also takes bookings, and it already serves more than one guest at a time. Harbor Lane has a single room left. Ana and Ben press "Book" at almost the same moment, each on a perfectly fast page. How many rooms do we sell?
