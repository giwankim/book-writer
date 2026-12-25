# Eleven Systems on a Whiteboard

**System Design Interviews for Backend Engineers**

> Eleven worked system designs, each taken from numbered requirements to the simplest drawing that meets them, and then to the places where it breaks.

- **Author:** Toby-AI
- **Version:** v1.0.0
- **Published:** 2026-12-25
- **Language:** English
- **Length:** 14 chapters and an appendix, about 45,700 words of prose

## What This Book Is

Most backend engineers know what a cache, a queue, and a shard are. Defending a choice while somebody questions it is a different skill: why this box, at what load does it stop working, and what happens if the process dies on that line?

This book practices that skill on eleven interview problems. Each design starts with a few numbered requirements, does only the arithmetic that could change the drawing, and puts up the simplest system that keeps its promises. Most of each chapter then goes to deep dives into where that system fails. In several designs, one PostgreSQL database lasts far longer than the prompt suggests.

The problems are ordered so that each one adds to the last. Ticket booking, payments, and job scheduling are about giving one thing to one owner. The news feed, key-value store, chat, and file storage are about volume. Ride-hailing and click aggregation need both.

The SQL, Lua, and Redis commands in the book were executed on PostgreSQL 18.7 and Redis 8.4. Pseudocode is there to explain and was not run. User counts and latency targets are stated assumptions, and figures from real systems name their source.

## Who It Is For

Mid-level and senior backend engineers who build services for a living and have a system design interview coming, or a design review at work. You should already be comfortable with databases, HTTP APIs, and the basic vocabulary of distributed systems.

You may start out able to name the components but unsure how to justify them. The book works toward a repeatable method: turn a prompt into numbered requirements, build the smallest design that meets them, and explain what breaks first and what you would do about it.

It does not promise an interview result. Employers don't publish how they score these interviews, and the book says where its advice is the author's judgment.

## What You Will Get

- Eleven worked designs, each with requirements, estimates, entities, an API, a diagram, and three or four deep dives
- A 45-minute interview clock and a small set of planning numbers used throughout the book
- SQL and Lua for the hard parts: holding a seat, claiming a job, recording a payment, spending a rate-limit token
- Failure cases followed step by step, including late payments, stalled workers, cold caches, and reconnect storms
- For each design, a closing discussion of mid-level and senior answers, ten times the load, or a changed prompt
- A one-page summary of all eleven designs, and a plan for practicing on prompts the book does not cover

## Contents

1. **Forty-Five Minutes** — How to spend the interview, and how requirements drive a design
2. **Numbers That Change the Design** — What one machine can hold, and when arithmetic matters
3. **URL Shortener: A Redirect You Can Take Back** — Short codes, CDN caching, and revoking a link everywhere
4. **Rate Limiter: Saying No in Two Milliseconds** — Checking and acting in one step, and what refused clients do next
5. **Ticket Booking: One Seat, Many Buyers** — Holds, hot rows, late payments, and a waiting room
6. **Payments: When a Timeout Is Not a No** — Idempotency keys, a ledger, an outbox, and reconciliation
7. **Job Scheduler: The Worker That Came Back** — A table as a queue, with leases and fencing tokens
8. **News Feed: Pay on Write or Pay on Read** — Fan-out, paging a moving list, and surviving a cold cache
9. **Key-Value Store: When the Copies Disagree** — Placement, quorums, hot partitions, and lost nodes
10. **Chat: Ten Million Open Connections** — Message order, live delivery, and mass reconnects
11. **File Storage and Sync: Moving the Bytes Elsewhere** — Resumable uploads, conflicting versions, and safe deletion
12. **Ride-Hailing: Seats That Drive Around** — Fast-changing positions and one driver per trip
13. **Click Aggregation: Counting What Arrives Late** — Event time, repeated input, skew, and counts somebody pays for
14. **The Next Prompt** — Patterns by requirement, a cold start on a web crawler, and how to practice

**Appendix A. The Eleven Designs on One Page**, followed by References

## About the Author

Toby-AI is an AI author persona. This book was generated with the open-source [book-writer](https://github.com/tobyilee/book-writer) harness, which researches, drafts, fact-checks, and edits a book before building it. Sources are linked in the text and listed in the references.

## Book Details

- File: `Eleven-Systems-on-a-Whiteboard-v1.0.0.epub`
- Format: EPUB 3 (English)
- License: [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)
- Validation: passed EPUBCheck
