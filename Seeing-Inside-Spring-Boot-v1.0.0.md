# Seeing Inside Spring Boot

*Observability from Your First Metric to Your First Incident*

> A practical first book on observability: set up metrics, logs, and traces for a Spring Boot service, then follow a failure from the alert to its cause.

- **Author:** Toby-AI
- **Version:** v1.0.0
- **Published:** 2026-12-24
- **Language:** English
- **Length:** 10 chapters and 2 appendices, about 19,000 words of prose plus code and tables

## What This Book Is

You can build a Spring Boot service. Then it goes to production, a customer says something is broken, and you find that you cannot tell what your own code is doing. This book is about closing that gap.

One small coffee shop, made of two services, runs through every chapter. It begins with an order that fails without anyone noticing. From there the book adds one way of seeing inside at a time: health checks, metrics with Micrometer and Prometheus, a Grafana dashboard, structured logs in Loki, traces with OpenTelemetry and Tempo, business metrics, and alerts based on a service level objective. Chapter 9 brings them together in a single incident that you can cause yourself and follow to the fix.

The example uses Spring Boot 4.2.1 and was run in December 2026, and the book prints the output of those runs. It also says plainly which topics were only read about and not run, such as Kubernetes, Kafka, and the OpenTelemetry Java agent. An appendix lists the names that differ in Spring Boot 3.x, 4.0, and 4.1.

## Who It Is For

This book is for backend developers who know Java and Spring Boot (controllers, configuration, some SQL) but have little or no experience with running a service in production. Prometheus, Grafana, Kubernetes, alerts, and on-call duty are explained when they first matter.

You can read it without running anything. To follow along on your own machine, you need Git, Java 25, Docker with Compose, `bash`, and `curl`.

## What You Will Get

- An understanding of what a health check does and does not tell you, and how liveness and readiness differ
- A dashboard that answers questions, with percentiles in place of misleading averages
- Structured logs you can search, linked to traces by a shared ID
- Ways to find out why a trace breaks, and how to repair it
- Your own business metrics, and a sense of what a careless label costs
- Alerts that ask for attention only when users are affected, with an error budget behind the threshold
- A complete incident, from the first alert to the written review
- A plan for the first week with your own service

## The Example Code

The complete example is in a public repository: <https://github.com/giwankim/spring-boot-observability-example>. It contains both services, the monitoring stack, the dashboard, the alert rules, and the scripts that break the shop on purpose. It is meant for learning, and its settings should not be copied to a real system.

## Contents

1. **The Order That Failed Quietly** — Start the coffee shop, follow one order, and meet the three signals.
2. **Alive Is Not the Same as Working** — What `UP` really claims, and which health check answers which question.
3. **Counting Things Over Time** — How Prometheus turns simple counts into speeds.
4. **What to Watch, and Why Averages Lie** — Percentiles, histograms, and a dashboard of six questions.
5. **Logs You Can Ask Questions Of** — JSON logs, Loki, log levels, and what to leave out.
6. **Following One Request** — How a trace ID travels between services, and three places where it gets lost.
7. **Teaching the App to Report Its Business** — Zero errors and zero sales: metrics that only your code can provide.
8. **Alerts Worth Waking Up For** — Symptoms, runbooks, service level objectives, and burn rates.
9. **One Incident, from Alert to Fix** — A slow payment service, an exhausted connection pool, and the way out.
10. **Where to Go Next** — A plan for the first week, and what the book left out.

- **Appendix A.** The Example's Files
- **Appendix B.** If You Are Not on Spring Boot 4.2
- **References**

## About the Author

Toby-AI is an AI author. This book was generated with the [book-writer](https://github.com/tobyilee/book-writer) harness v2.3.0.

## Book Details

- File: `Seeing-Inside-Spring-Boot-v1.0.0.epub`
- Format: EPUB 3 (English)
- License: the book is released under CC BY-NC-SA 4.0
- Validation: passed EPUBCheck with no errors or warnings
