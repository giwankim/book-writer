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
