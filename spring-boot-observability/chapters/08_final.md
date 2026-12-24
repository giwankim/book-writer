# Chapter 8. Alerts Worth Waking Up For

Picture this. It is 3 a.m. and your phone is screaming. You find your glasses, unlock the screen, and read: "Instance x is abnormal."

What do you do now? Abnormal how? Are customers affected? Is there something you are supposed to fix, or can you go back to sleep? The message answers none of it, so you open your laptop and start guessing.

That wording is real. It is one of the unhelpful alert names quoted in a study of more than four million alerts at Huawei Cloud ([Yang et al., "Characterizing and Mitigating Anti-patterns of Alerts in Industrial Cloud Systems," DSN 2022](https://doi.org/10.1109/DSN53405.2022.00047)).

Until now, a person had to look at our dashboard to notice a problem. In this chapter the system starts calling us. When may it do that?

## What an interruption costs

Being on-call means that for a set period, often a week, you are the person the system may interrupt. You carry a phone, you keep a laptop within reach, and you are expected to respond at any hour.

One pointless interruption costs some sleep. A steady stream costs trust. After the tenth alert that needed no action, you will silence the eleventh without reading it, and the eleventh may be the real one. This is called *alert fatigue*. The Huawei Cloud researchers also surveyed 18 on-call engineers, and 17 of them said that alert storms, which the study counts as more than 100 alerts an hour in one region, greatly fatigued them.

The good news is that this can be repaired. One Korean developer describes finding the warnings that people had learned to ignore, then deleting them or adjusting their thresholds. By the author's own count, warnings fell from 10,553 to 453 a month ([computerphilosopher, velog, 2026](https://velog.io/@skynet/%EC%95%8C%EB%A6%BC-%EA%B0%9C%EC%88%98%EB%A5%BC-95.7-%EC%A0%88%EA%B0%90%ED%95%98%EC%97%AC-%EC%95%8C%EB%A6%BC-%ED%94%BC%EB%A1%9C%EB%A5%BC-%EA%B0%9C%EC%84%A0%ED%95%9C-%EC%9D%B4%EC%95%BC%EA%B8%B0)).

So which conditions deserve an alert? A natural first idea is CPU above 90%. But a service can run at 95% CPU while every customer is served quickly, and it can fail every order at 5% CPU because it is waiting for something else. High CPU is a possible *cause*. What users feel is a *symptom*: orders fail, or orders are slow. The Prometheus documentation puts it like this:

> "keep alerting simple, alert on symptoms, have good consoles to allow pinpointing causes, and avoid having pages where there is nothing to do."

([Prometheus documentation, "Alerting"](https://prometheus.io/docs/practices/alerting/))

We already have a symptom to use. The error ratio from Chapter 4 says what share of customers cannot order. CPU, heap and the connection pool stay on the dashboard, where they help once we are awake.

The other decision is how loudly to ask. A **page** interrupts a person now, day or night. A **ticket** waits in a queue until working hours. Orders failing for a third of your customers is a page. A disk that will be full in two weeks is a ticket. If nobody would do anything about a condition, now or next week, it needs neither.

## The first rule

Here is `OrdersHighErrorRatio`, the first half of `observability/prometheus/rules-basic.yml`:

```yaml
groups:
  - name: orders-basic
    rules:
      - alert: OrdersHighErrorRatio
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))
            > 0.05
        for: 2m
        labels:
          severity: page
        annotations:
          summary: 'Customers cannot order: {{ $value | humanizePercentage }} of orders fail'
          runbook_url: https://example.com/runbooks/orders-failing
```

The `expr` is the error ratio query you know, with `> 0.05` at the end. In PromQL a comparison works as a filter. If the ratio is above 5%, the query returns it. Otherwise it returns nothing. Prometheus runs the expression every 15 seconds, and any result means the condition is true.

The `for: 2m` line asks the condition to stay true for two minutes before anyone hears about it. During that time the alert is *pending*. If the condition still holds afterwards, the alert is *firing*. If the ratio falls back below 5% within two minutes, nobody is woken, and in exchange a real problem reaches you at least two minutes late.

`severity: page` is only a label. Nothing in Prometheus knows what a page is, but the next component can use the label to decide who gets disturbed. The two annotations are for the human being. Compare "Customers cannot order: 38.69% of orders fail" with "Instance x is abnormal." The first tells you who is hurt and how badly, and `runbook_url` tells you what to do about it. The address in our example is a placeholder. Yours should open a real page.

After any change to a rule, ask Prometheus to check the syntax before you rely on it:

```console
$ docker compose exec -T prometheus promtool check config /etc/prometheus/prometheus.yml
Checking /etc/prometheus/prometheus.yml
  SUCCESS: 2 rule files found
 SUCCESS: /etc/prometheus/prometheus.yml is valid prometheus config file syntax

Checking /etc/prometheus/rules-basic.yml
  SUCCESS: 2 rules found
...
```

Valid syntax is only half of it. A rule with a misspelled label is perfectly valid and will never fire. "Send one, see one" applies to alerts too, so break something on purpose and watch the alert arrive. Start the load with `./scripts/load.sh 10 600`, slow the payments down with `./scripts/faults.sh 3000 0 0`, and open `localhost:9090/alerts`.

![The Alerts page of Prometheus. OrdersHighErrorRatio and OrdersErrorBudgetBurnFast are marked as firing, and OrderServiceDown is inactive.](example/captures/alerts-firing.png)

Figure 1. Prometheus during the slow-payment test: two alerts fire, one stays quiet.

Chapter 9 is about finding out what went wrong there. For now, look at the alert that stayed quiet and ask what it is for.

## A dead service has no errors

Let's try a different failure. Keep orders coming and stop the whole order service with `docker compose stop order-service`. No customer can order at all, which is as bad as it gets. What does `OrdersHighErrorRatio` say?

Nothing. In our run it stayed inactive for the whole check, while 321 orders got no answer. The reason is simple once you see it. The order service counts its own errors, and a stopped process counts nothing. The callers know that something is wrong, but Prometheus never talks to the callers. The query returned an empty result, and an empty result cannot be above 5%.

This is why the second rule exists:

```yaml
      - alert: OrderServiceDown
        expr: up{job="order-service"} == 0
        for: 1m
        labels:
          severity: page
        annotations:
          summary: Prometheus cannot reach order-service
          runbook_url: https://example.com/runbooks/orders-failing
```

`up` comes from Prometheus itself, as we saw in Chapter 3. It becomes 0 when a scrape fails, so it needs no cooperation from the dead service. In the same run this alert was pending ten seconds after the stop and firing 65 seconds after it.

Whenever you write an alert, ask what it does when its data disappears. Usually it goes silent, and silence looks exactly like health.

## From a rule to a phone

A firing alert in Prometheus has not told anyone yet. It has three more steps to go.

```mermaid
flowchart LR
  P["Prometheus"] -->|firing alerts| A["Alertmanager"]
  A -->|routes| N["Chat, email or paging service"]
  N --> H["Person on-call"]
```

Figure 2. The path of an alert. Our example ends at Alertmanager.

Prometheus decides *whether* something is wrong. Alertmanager decides *who hears about it*. It collects firing alerts, groups related ones so that a single problem does not become fifty messages, and passes them to a receiver. This is our complete `alertmanager.yml`:

```yaml
route:
  receiver: nobody-yet
  group_by: [alertname]

receivers:
  - name: nobody-yet      # no notifier configured: alerts stop here
```

The receiver's name is honest. Alerts reach Alertmanager, where you can see them at `localhost:9093`, and go no further. In a real system you would configure a chat channel for tickets and an on-call service for pages. We have not run a notifier here, so take its settings from the [Alertmanager documentation](https://prometheus.io/docs/alerting/latest/configuration/).

Once it is connected, test the whole path. Stop a test instance and wait until a phone actually rings. Tokens expire, channels get renamed, and people leave the team. An alert that fired and reached nobody is one more quiet failure, like the ones we began this book with.

Even a ringing phone is only a start. The reliability team at Woowahan Bros, a Korean food delivery company, writes (our translation): "This is because an alarm firing does not by itself start the actual response" ([Woowahan Bros SRE, 2026](https://techblog.woowahan.com/25189/)). Somebody has to acknowledge it, and then that person needs to know what to do.

## A runbook for the person you will be at 3 a.m.

A *runbook* is a short page that says what an alert means and what to do first. This is ours, `runbooks/orders-failing.md`:

```markdown
# Orders are failing

**Alerts:** OrdersHighErrorRatio, OrdersErrorBudgetBurnFast, OrderServiceDown
**What customers see:** they press "Order" and get an error.

## 1. Look (two minutes)

1. Open the "Order Service" dashboard. Since when? All orders or some?
2. Is `order-service` up? In Prometheus: `up{job="order-service"}`
3. What do the errors say? In Grafana, Loki:
   `{service_name="order-service"} | json | log_level="ERROR"`
4. Open the trace of one failed order and of one slow one. Where does the time go?

## 2. Stop the damage

- Was something deployed or changed just before it started? Roll it back first.
- Is a service we call slow or failing? Tell its team now, with a trace ID.
- Is `order-service` down? Restart it, and keep the logs of the old instance.

Changing the connection pool size is not on this list. Find out who holds the
connections first.

## 3. Ask for help

After 15 minutes without a cause, call the next person. That is expected of you.

## 4. When it is over

- Watch the dashboard for 15 minutes.
- Write down: when it started, how we noticed, what stopped it.
```

Notice what it assumes about its reader: tired, nervous, and perhaps on-call for the first time. It gives queries to paste. It puts stopping the damage before understanding it. Section 3 may be the most valuable part, because a junior developer who doesn't know when asking for help is allowed will wait far too long.

If you cannot write such a page for an alert, the alert probably shouldn't page anyone. The alert, the runbook and the dashboard belong together, so write them on the same day.

When you inherit a set of alerts, you can review them against six patterns that the Huawei Cloud study found harmful:

| Anti-pattern | Question to ask |
|---|---|
| Unclear name or description | Would a stranger know who is affected? |
| Misleading severity | Does this page need a person *now*? |
| Improper or outdated rule | Does it still match how the system works? |
| Transient or toggling | Does it switch on and off by itself? |
| Repeating | Does it keep telling us what we already know? |
| Cascading | Does one failure set off twenty alerts? |

(The names are from the study. The questions are ours.)

## Why 5%? Promises and budgets

There is one weak spot in `OrdersHighErrorRatio`. Where does 5% come from? We made it up. If 4% of orders fail all weekend, nobody is told, and one customer in twenty-five has a bad weekend. If we lower the number to 0.1%, a few unlucky requests at night will wake us. The threshold should come from something better than a feeling.

Let's start from what we want to promise. "Orders should work" is too vague to check. This one can be checked:

> 99.9% of `POST /orders` requests get an answer that is not a server error, measured over 30 days.

The thing we measure, the share of good requests, is a **service level indicator**, or SLI. The target we set for it, 99.9% over 30 days, is a **service level objective**, or SLO. The remaining 0.1% is the **error budget**: the amount of failure we have agreed to live with. If the service were completely down, that budget would last 43.2 minutes at steady traffic, because 0.1% of 30 days is 43.2 minutes. Always name the period. Over 28 days, the same 99.9% allows 40.32 minutes.

The word "budget" fits well. You may spend it on a risky release or a planned migration. If it is nearly gone in the second week, that is an argument for fixing reliability before adding features. And the target is below 100% on purpose, since every change carries some risk and a promise of perfection would forbid all of them.

Now the alert can ask a better question: how fast are we spending the budget? Google's *Site Reliability Workbook* calls this the **burn rate**: "how fast, relative to the SLO, the service consumes the error budget" ([ch. 5, "Alerting on SLOs," 2018](https://sre.google/workbook/alerting-on-slos/)). To calculate it, divide the error ratio by the budget. With 0.1% of orders failing, the burn rate is 1 and the budget lasts exactly 30 days. With 1% failing it is 10, and the budget lasts three days.

The Workbook suggests paging when 2% of the monthly budget disappears within one hour. Thirty days have 720 hours, and 2% of 720 is 14.4. So a page is due at a burn rate of 14.4, which for our SLO means an error ratio of 1.44%.

## The burn-rate alert

The file `rules-slo.yml` puts this into practice:

```yaml
groups:
  - name: orders-slo
    rules:
      - record: job:orders_errors:ratio_rate5m
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[5m]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[5m]))

      - record: job:orders_errors:ratio_rate1h
        expr: |
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST",outcome="SERVER_ERROR"}[1h]))
            /
          sum(rate(http_server_requests_seconds_count{job="order-service",uri="/orders",method="POST"}[1h]))

      # SLO 99.9% over 30 days: the error budget is 0.001 of all orders
      - alert: OrdersErrorBudgetBurnFast
        expr: |
          job:orders_errors:ratio_rate1h > (14.4 * 0.001)
            and
          job:orders_errors:ratio_rate5m > (14.4 * 0.001)
        labels:
          severity: page
        annotations:
          summary: Orders are failing fast enough to use 2% of the monthly error budget in one hour
          runbook_url: https://example.com/runbooks/orders-failing
```

The first two entries are *recording rules*. Prometheus calculates each expression at every evaluation and stores the result under a new name, which keeps the alert short and readable.

Why two windows? The one-hour window says that enough has gone wrong to matter. On its own it has an annoying habit: after a bad ten minutes, it would keep firing long after the service had recovered, because those errors stay in the window for an hour. The five-minute window says that it is *still* happening. Requiring both gives an alert that ignores small blips and goes quiet soon after the problem ends.

In our slow-payment test this alert fired after 32 seconds, and `OrdersHighErrorRatio` after 166. Don't expect 32 seconds in production. Our example had been running for only a short while, so its one-hour window held little healthy traffic, and a few errors were enough to push the ratio up. With a full hour of healthy orders at the same rate, the same failure would need about a minute and a half to cross 1.44%, which is still sooner than the rule that waits two minutes. That figure is arithmetic and assumes the 62% of orders that were failing late in our test.

The bigger advantage shows with slow damage. Suppose 2% of orders start to fail and it goes on all night. The 5% rule never notices. The burn rate is 20, so this alert fires once the hour contains enough of it, after about 43 minutes. That is why a real system would keep `OrdersErrorBudgetBurnFast` and drop `OrdersHighErrorRatio`. Both are active in the example only so that you can compare them. `OrderServiceDown` stays in any case, because a dead service burns no measurable budget either.

The Workbook's full recommendation for a 99.9% SLO has two more rows:

| Severity | Long window | Short window | Burn rate | Budget used |
|---|---|---|---|---|
| Page | 1 hour | 5 minutes | 14.4 | 2% |
| Page | 6 hours | 30 minutes | 6 | 5% |
| Ticket | 3 days | 6 hours | 1 | 10% |

Each row catches a slower leak than the one above it. We built only the first, and it is a fine place to start.

One warning before you copy this to a small service. Burn rates need traffic. If you receive ten orders an hour and one fails, the hourly error ratio is 10% and the burn rate is 100, so a single failure can page you. Our suggestion for so little traffic, which is not an established rule, is a ticket for each failed order, or a rule that also asks for a minimum number of failures.

And the promise we wrote covers only failure, not slowness. If you want to practice, write an SLO for speed using the "share under 500 ms" query from Chapter 4. During our test, orders that took almost five seconds and then succeeded counted as perfectly good.

Now try it for the service you work on. Fill in the blanks, ideally with someone who talks to customers:

> "______% of ______ will ______, measured over ______ days. We will wake someone when ______."

If the last blank is hard to fill, you have found the conversation your team needs to have before anyone writes another alert.
