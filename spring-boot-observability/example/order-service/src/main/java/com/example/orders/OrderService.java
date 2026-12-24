package com.example.orders;

import java.util.Optional;
import java.util.UUID;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final JdbcClient jdbc;
    private final PaymentClient payments;
    private final MeterRegistry meters;

    OrderService(JdbcClient jdbc, PaymentClient payments, MeterRegistry meters) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.meters = meters;
    }

    @Transactional
    Order place(PlaceOrderRequest request) {
        Order order = new Order(UUID.randomUUID().toString(), request.customerId(), request.item(),
                request.quantity(), request.paymentMethod(), OrderStatus.PENDING);
        insert(order);
        log.debug("Order {} saved, calling payments", order.id());

        PaymentStatus payment = payments.charge(order);
        OrderStatus status = payment == PaymentStatus.APPROVED ? OrderStatus.PAID : OrderStatus.DECLINED;
        updateStatus(order.id(), status);

        Counter.builder("orders.processed")
                .description("Orders by final result")
                .tag("result", status.name().toLowerCase())
                .register(meters)
                .increment();
        log.info("Order {} placed: status={}", order.id(), status);
        return new Order(order.id(), order.customerId(), order.item(), order.quantity(),
                order.paymentMethod(), status);
    }

    Optional<Order> find(String id) {
        return jdbc.sql("""
                        select id, customer_id, item, quantity, payment_method, status
                        from orders where id = ?""")
                .param(id)
                .query(Order.class)
                .optional();
    }

    private void insert(Order order) {
        jdbc.sql("""
                        insert into orders (id, customer_id, item, quantity, payment_method, status)
                        values (?, ?, ?, ?, ?, ?)""")
                .params(order.id(), order.customerId(), order.item(), order.quantity(),
                        order.paymentMethod().name(), order.status().name())
                .update();
    }

    private void updateStatus(String id, OrderStatus status) {
        jdbc.sql("update orders set status = ? where id = ?")
                .params(status.name(), id)
                .update();
    }
}
