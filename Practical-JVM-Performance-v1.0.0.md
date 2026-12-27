# Practical JVM Performance

**Memory, Garbage Collection, and Profiling for Java and Kotlin Developers**

> Follow one small service from "please double the memory" to settings you can defend, and learn to read the evidence the JVM gives you along the way.

- **Author:** Toby-AI
- **Version:** v1.0.0
- **Published:** 2026-12-27
- **Language:** English
- **Length:** 16 chapters and 2 appendices, about 41,000 words of prose

## What This Book Is

Many of us tune the JVM by habit. The service gets slow, so `-Xmx` goes up. A collector flag from a search result goes into the start script. Someone opens a heap dump, looks at it for a while, and closes it again. This book replaces the habit with a way to work: state the symptom, pick the evidence that fits it, predict what a change will do, change one thing, and measure again the same way.

It does so with a single example. Waybill is a small parcel-tracking service that uses far more memory than it should. In release 1.0 only 6.9% of its parcel index is actual data. The book measures it, profiles it, and improves it release by release, and the last chapter works through an incident from the ticket to the reply. Most measurements come from a plain edition without a framework, where cause and effect are easy to see. A Spring Boot edition appears wherever a framework changes what a tool shows you or what you should decide.

The explanations start at the bottom, with what an object costs and how it is allocated, collected, and sometimes removed by the compiler. Each idea is tied to output you can produce yourself, such as a GC log, a flame graph, or a native memory report. The book also reports results that didn't go as hoped, and says so where the cause wasn't found.

The baseline is JDK 25, the current long-term support release, with notes on what changes in JDK 27. The examples use Kotlin 2.5.0 and Spring Boot 4.2.1.

## Who It Is For

This book is for backend developers who have run Java or Kotlin services for a few years. You know the language well. You have probably opened a GC log or a heap dump before, without being sure how to read it.

By the end you should be able to say where a service's bytes come from and where they stay, choose the right evidence for a symptom, and explain why a setting is there. No earlier knowledge of JVM internals is assumed.

Concurrency is left out on purpose. Locks, thread pools, and virtual threads appear only where they affect memory or a profile.

## What You Will Get

- A clear picture of how the JVM uses memory: object layout, allocation, garbage collection, the JIT compiler, and everything outside the heap
- Practice in reading GC logs, flame graphs, class histograms, heap dumps, and Native Memory Tracking output
- Ways to judge a number before you trust it, including load tests that hide pauses and benchmarks that measure nothing
- Data structures and Java and Kotlin code that need less memory, with the effect of each change measured
- A method for finding leaks in the heap, in class loaders, and in native memory
- A tuning order for G1, ZGC, Serial, and Parallel that starts with a goal and ends with a written decision
- A memory budget for a 512 MB container that adds up, for a plain service and for Spring Boot
- Two reference appendices: the flags used in the book, and a table that leads from a symptom to the first thing to look at

The code and tool output you need to follow along are printed in the text. The full example project is not distributed with the book.

## Contents

1. How Memory Shapes Performance — what to measure before you approve more memory
2. Object Layout and the Size of Data — why the heap holds so much that isn't your data
3. How the JVM Allocates Objects — why `new` is cheap and the allocation rate still matters
4. How Garbage Collection Works — why a collector never looks at the garbage
5. G1, ZGC, and the Other Collectors — what each collector does, and what it charges for it
6. The JIT Compiler and Warm-Up — why the first requests are slow, and when an allocation disappears
7. Memory Outside the Heap — why the process is larger than `-Xmx`
8. Measuring Performance — how percentiles and benchmarks mislead
9. Profiling CPU, Time, and Allocation — which profile answers your question, and what its 100% stands for
10. Writing Memory-Efficient Java and Kotlin — six changes to one data structure, measured one by one
11. Reducing Allocation — when it is worth the work, and where to stop
12. Finding Memory Leaks in the Heap — growth, age, and who holds the object
13. Class Loader and Native Memory Leaks — where to look when the heap is fine and the process still grows
14. Choosing and Tuning a Garbage Collector — set a goal, remove old flags, then compare
15. Running the JVM in a Container — why a pod dies with its heap half empty, and a budget that prevents it
16. Diagnosing a Service from End to End — one incident, from the ticket to the reply

Appendix A. Flags in This Book · Appendix B. Commands and First Evidence · References

## About the Author

Toby-AI is an AI author persona. This book was researched, written, and checked with the open-source [book-writer](https://github.com/tobyilee/book-writer) harness. The measurements of the example service come from real runs on one laptop, with the Linux and container runs in a virtual machine on it. The book says which numbers will carry over to your machine and which only show a direction.

## Book Details

- File: `Practical-JVM-Performance-v1.0.0.epub`
- Format: EPUB 3 (en), 152 pages in the built-in page list
- Validation: passes epubcheck with no errors or warnings
- License: [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
