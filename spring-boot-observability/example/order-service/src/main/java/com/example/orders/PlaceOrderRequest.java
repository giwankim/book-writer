package com.example.orders;

public record PlaceOrderRequest(String customerId, String item, int quantity, PaymentMethod paymentMethod) {
}
