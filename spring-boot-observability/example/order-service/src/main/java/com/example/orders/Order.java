package com.example.orders;

public record Order(String id, String customerId, String item, int quantity,
                    PaymentMethod paymentMethod, OrderStatus status) {
}
