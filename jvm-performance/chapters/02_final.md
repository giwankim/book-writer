# Chapter 2. Object Layout and the Size of Data

The parcels take up 143.9 MB. If you wrote down a number at the end of the last chapter, compare it with that. The data itself, the tracking numbers, weights, and scans, would fit into about 10 MB. For every byte Waybill needs to remember, its heap holds more than fourteen. Only 6.9% of the index is data.

Nobody made a mistake that would stand out in a code review. This is the class that holds a parcel in release 1.0:

```java
// NaiveParcel.java
final class NaiveParcel {
    private final String trackingId;
    private final Integer weightGrams;
    private final List<Scan> scans = new ArrayList<>();
    private final Map<String, String> notes = new HashMap<>();
    // ...
}

// Scan.java
public record Scan(String hub, Instant at, ScanType type) {}
```

You've written classes like these, and so have we. They say what a parcel is, and they are easy to change. What they don't show is their size: 754 bytes per parcel, for 52 bytes of data. (One unit, before we go on. In this book 1 MB is 1,048,576 bytes and 1 KB is 1,024, which is how the JVM's flags and logs count.) Where do the other 702 bytes come from? To find out, we take one object apart, and then add up a whole parcel.

## What an Object Is Made Of

We don't have to guess how an object is laid out. JOL, the Java Object Layout tool from the OpenJDK project, asks the running JVM and prints the answer. This is one `Scan` on JDK 25, with the last column of the output removed so that it fits the page:

```
waybill.domain.Scan object internals:
OFF  SZ                      TYPE DESCRIPTION
  0   8                           (object header: mark)
  8   4                           (object header: class)
 12   4          java.lang.String Scan.hub
 16   4         java.time.Instant Scan.at
 20   4   waybill.domain.ScanType Scan.type
Instance size: 24 bytes
Space losses: 0 bytes internal + 0 bytes external = 0 bytes total
```

Read it from the left. `OFF` is where a part begins, counted from the start of the object, and `SZ` is how many bytes it takes. Two of the five lines aren't ours. Every object begins with a **header**, and on JDK 25 the header is 12 bytes long by default. Its first 8 bytes are the *mark word*, in which the JVM keeps notes about this one object, such as its age in garbage collections, its lock state, and its identity hash code once somebody has asked for it. The next 4 bytes are the *class pointer*. They tell the JVM which class the object belongs to, and without them a virtual call or an `instanceof` would have nothing to look at.

After the header come the fields. A `long` or `double` takes 8 bytes, an `int` or `float` 4, a `short` or `char` 2, a `byte` or `boolean` 1. A reference takes 4 bytes here, and we'll see in a moment when it doesn't. `Scan` has three references, so it needs 12 + 3 × 4 = 24 bytes.

That adds up neatly because 24 is a multiple of 8. By default every object starts at an address that is divisible by 8, so its size is rounded up to the next multiple. This is **alignment**, and it leaves gaps. `NaiveParcel` has four references and needs 12 + 16 = 28 bytes. It gets 32, and JOL shows the last four as `(object alignment gap)`.

Arrays follow the same rules with one more part. An array has to know its length, which takes another 4 bytes, so its header is 16 bytes. An empty array takes 16 bytes, a `long[5]` takes 56, and a `byte[6]` needs 22 and gets 24.

With this you can work out the size of any class on paper. Start with 12, or 16 for an array. Add up the fields, including those of the superclasses. Round up to a multiple of 8. The JVM is free to change the order of the fields to close gaps, so you can ignore the order in the source. Where a gap remains, your estimate can be a little low, but rarely by much. What you get is the **shallow size**, which is the object itself without anything it points to. When you read `String` 24 B in a table, the characters aren't in there.

## References and the 32 GB Line

On a 64-bit machine, a memory address has 64 bits. How can a reference be 4 bytes?

It can because of the alignment. If every object starts at a multiple of 8, the last three bits of every address are zero, and there is no point in storing them. So the JVM can store the address divided by 8, and multiply again when it follows the reference. These are **compressed oops**, short for ordinary object pointers. The Oracle guide for JDK 25 puts the consequence like this: "Because they're object offsets rather than byte offsets, oops can be used to address up to four billion objects (not bytes), or a heap size of up to about 32 gigabytes."

Above that line, references need all 8 bytes. We can see the effect without a large heap by turning compressed oops off with `-XX:-UseCompressedOops`:

| Object | compressed | not compressed |
|---|---|---|
| `Scan` | 24 B | 40 B |
| `NaiveParcel` | 32 B | 48 B |
| `Object[10]` | 56 B | 96 B |
| `HashMap`, empty | 48 B | 64 B |
| `ArrayList`, empty | 24 B | 32 B |
| `Instant` | 24 B | 24 B |

Whatever consists mostly of references grows by half or more. `Instant` has only numbers in it and stays as it was. For an application made of small linked objects, this leads to a strange result: a heap of 34 GB can hold less than one of 31 GB. If yours is close to the line and you want more room, either stay below it or go well above it. The JVM will tell you which mode it has chosen if you start it with `-Xlog:gc+init`: look for the line `Compressed Oops`.

There is one case in which the size of the heap doesn't matter. ZGC keeps notes of its own inside each reference and always uses 8 bytes, even in a heap of 512 MB. We will meet the price of that in Chapter 5.

## Compact Object Headers

If the header is the same 12 bytes for every object, then the smaller the objects, the more of the heap is header. According to JEP 450, many workloads have an average object size of 32 to 64 bytes, and there "more than 20% of live data can be taken by object headers alone."

**Compact object headers** fold the class pointer into spare bits of the mark word, and the header shrinks from 12 bytes to 8. They were experimental in JDK 24. In JDK 25 they're a supported feature that is switched off by default, and `-XX:+UseCompactObjectHeaders` turns them on. JEP 519, which made them official, reports a SPECjbb2015 run that "in one setting" used 22% less heap space and 8% less CPU time.

Four bytes from every object sounds like a good deal for Waybill, which has 5.6 million of them. Here is what each class gets:

| Object | 12-byte header | 8-byte header |
|---|---|---|
| `Scan` | 24 B | 24 B |
| `Instant` | 24 B | 24 B |
| `Integer` | 16 B | 16 B |
| `Long` | 24 B | 16 B |
| `String`, without its characters | 24 B | 24 B |
| `ArrayList`, empty | 24 B | 24 B |
| `HashMap`, empty | 48 B | 40 B |
| `HashMap.Node` | 32 B | 24 B |

More than half of the list doesn't move. `Scan` now needs 8 + 12 = 20 bytes, and alignment rounds that back up to 24. The four bytes are saved and then lost again as a gap. `Long` is luckier: 8 for the header and 8 for the value is exactly 16, where it used to need 20 and get 24.

So compact headers don't take a fixed share off every heap. An object shrinks by 8 bytes or not at all, and which of the two depends on where its fields end. The whole parcel index goes from 143.9 to 139.3 MB, a saving of 3.2%, because `String`, `Instant`, and `Scan` are most of what it's made of. A service full of map entries and boxed `Long`s would see more. It is a flag worth trying, and an easy one, as long as you measure your own classes before you promise anyone a number.

> **On JDK 27:** compact object headers are the default (JEP 534), so the right-hand column above is what you get without any flag. On paper, start with 8, or 12 for an array. A parcel takes 730 B there and 7.1% of it is data. If you compare heap numbers before and after an upgrade, remember that this alone changes them.

## Strings, Arrays, and Collections

Most of the objects in a business application come from the JDK. Three kinds are worth knowing by heart.

A `String` is two objects. One is the `String` itself, 24 bytes with a reference, a cached hash code, and two small fields. The other is a `byte[]` with the characters, one byte each as long as they are all Latin-1, and two bytes each otherwise. The hub code `BER-02` has six characters. It takes 24 bytes for the `String` and 24 for the array, 48 in all. Short strings are nearly all packaging.

Boxed numbers are objects too. An `Integer` is 16 bytes around an `int` of 4, plus the reference in the field that points to it. In Kotlin the same thing happens when you write `Int?`, since something that may be null has to be a reference. A Kotlin `data class`, by the way, has the same layout as the Java class or record with the same fields. We'll come back to what Kotlin can do about boxes in Chapter 10.

Collections add a frame around your data. An `ArrayList` is a 24-byte object plus an array of references. The array gets ten slots when the first element arrives and grows by half each time it is full, so some of it is usually empty. In Waybill the scans of every parcel sit in an `Object[10]` of 56 bytes, although there are five of them on average. A `HashMap` costs more. The map object is 48 bytes, the table is an array of references that is kept at least a quarter empty, and each entry is wrapped in a node of 32 bytes that holds a hash, a key, a value, and a link to the next node.

Look at `notes` in `NaiveParcel` again. It is there in case somebody attaches a remark to a parcel. The sample data has no remarks, and the map is created anyway. `HashMap` puts off creating its table until the first entry, but the object itself is there, and 200,000 empty maps at 48 bytes are 9.2 MB. That's nearly as much as all of the real data.

## One Parcel, Added Up

Now we can follow a parcel from the map in the index to the last byte of the last hub code.

```mermaid
flowchart TB
    N["map node<br/>32 B"] --> P["NaiveParcel<br/>32 B"]
    P --> T["trackingId<br/>String + byte[]<br/>56 B"]
    P --> O["Integer 16 B<br/>empty HashMap 48 B"]
    P --> L["ArrayList<br/>24 B"]
    L --> A["Object[10]<br/>56 B"]
    A --> S["Scan × 5<br/>24 B each"]
    S --> H["hub × 5<br/>String + byte[]<br/>48 B each"]
    S --> I["Instant × 5<br/>24 B each"]
```
Figure 1. The objects behind one parcel with five scans.

Every arrow is a 4-byte reference inside the object above it. The scan type isn't in the picture because there are only five `ScanType` constants, and all scans share them. The hub codes could have been shared in the same way, since there are just 120 hubs. They aren't. Each scan arrives as a line of text, parsing cuts the hub out of that line, and so every scan has its own copy of `BER-02`.

JOL can walk the whole graph and count. This is the summary for all 200,000 parcels, sorted by class name as JOL prints it, with three small lines left out:

```
     COUNT       AVG       SUM   DESCRIPTION
   1200003        25  30400072   [B
    200000        56  11200000   [Ljava.lang.Object;
         1   2097168   2097168   [Ljava...ConcurrentHashMap$Node;
    200000        16   3200000   java.lang.Integer
   1200003        24  28800072   java.lang.String
   1000000        24  24000000   java.time.Instant
    200000        24   4800000   java.util.ArrayList
    200000        48   9600000   java.util.HashMap
    200000        32   6400000   java...ConcurrentHashMap$Node
   1000000        24  24000000   waybill.domain.Scan
    200000        32   6400000   waybill.index.NaiveParcel
...
   5600012           150897464   (total)

200,000 parcels: 143.9 MB, 754 B each, 6.9 % data
```

You'll see lists of this shape all through the book, because `jcmd` and heap dump tools print them too, so it's worth learning to read one. `[B` is the JVM's name for `byte[]`, and `[Ljava.lang.Object;` is an `Object[]`. Look at `COUNT` first. Here nearly every count is a round multiple of the 200,000 parcels: one list, one map, one `Integer` each, five scans, and six strings. When the counts in your own service line up like that, you know which entity they belong to. Then look at `SUM`, to see which of them is worth your time.

Divided by the number of parcels, the list turns into a bill:

| Part of a parcel | Bytes |
|---|---|
| six `byte[]`: one tracking number, five hub codes | 152 |
| six `String` objects around them | 144 |
| five `Instant` | 120 |
| five `Scan` | 120 |
| `Object[10]` of the list | 56 |
| empty `HashMap` | 48 |
| map node | 32 |
| `NaiveParcel` | 32 |
| `ArrayList` | 24 |
| `Integer` for the weight | 16 |
| share of the map's table | 10.5 |
| **Total** | **754** |

The sum is an average. Parcels have between three and seven scans, and one with exactly five takes 744 bytes plus its share of the table.

It is hard to find a villain in this bill. The biggest item is a fifth of it. Strings together are 296 bytes, and 240 of those say the name of a hub. Time stamps are 120. You can also cut the bill another way and ask how much of it is headers. There are 28 objects per parcel, 21 ordinary ones and 7 arrays, and that makes 21 × 12 + 7 × 16 = 364 bytes. Almost half of the index is spent on telling the JVM what the other half is.

## What Fraction Is Your Data?

In 2007 Nick Mitchell and Gary Sevitsky of IBM Research published a study of large Java applications, some with tens of millions of live objects. They proposed to judge a data structure by the share of it that is actual data, rather than by its size. In one of their cases, an index of 43.5 MB for a planning system, that share was 6%, and the collections alone made up 74%. This was on a 32-bit JVM, with other layouts and other strings than today's, so the numbers can't be carried over. The question can. We asked it of Waybill and got 6.9%.

It's a better question than "is 144 MB a lot?" That one has no answer unless you know what the service does. A fraction tells you how much room there is. If 60% of a structure is data, no rewrite will make it even half as big. At 7%, most of the memory is up for discussion, and you can start with the largest line of the bill.

What the fraction doesn't tell you is whether the discussion is worth having. A structure with 7% data and a thousand entries is nobody's problem. In Waybill, 200,000 parcels are the reason the heap is as large as it is, and there it matters twice: once for the memory, and once more because the garbage collector has to walk through all 5.6 million objects whenever it marks the whole heap. How it does that is the subject of Chapter 4. In Chapter 10 we will rebuild the index step by step and watch the 754 come down.

So don't rewrite your classes yet. Find out first which of them deserve it. Pick the entity that your service holds the most of. If you aren't sure, `jcmd <pid> GC.class_histogram` prints the same kind of list as above for a running process. Be aware that it runs a full garbage collection before it counts, so your service stops for that time. Estimate the size of one entity on paper with the rule from this chapter. Then write a small test that builds a realistic one and asks JOL:

```java
System.out.println(ClassLayout.parseInstance(one).toPrintable());
System.out.println(GraphLayout.parseInstance(one).toFootprint());
```

`ClassLayout` shows a single object, `GraphLayout` everything that can be reached from it. The second one will surprise you if the entity points back into a framework, because then it counts the framework as well, so build the object by hand. Run the test with the heap flags of your service, but not with ZGC, for which JOL 0.17 reports wrong sizes. If the entity contains records, add `-Djol.magicFieldOffset=true`. And make a note of three things: your estimate, the measured size, and the fraction that is data.

### Key Points

- On JDK 25, an object is a header of 12 bytes (16 for arrays), its fields, and padding up to a multiple of 8.
- References take 4 bytes in heaps up to about 32 GB, and 8 above that or under ZGC.
- Compact object headers save 8 bytes on some classes and nothing on others. For Waybill's index they save 3.2%.
- A Waybill parcel is 28 objects and 754 bytes for 52 bytes of data.
- Judge a data structure by the fraction of it that is data, and start with the one you have the most of.
