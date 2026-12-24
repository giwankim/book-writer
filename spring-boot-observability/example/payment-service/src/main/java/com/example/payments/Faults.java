package com.example.payments;

public record Faults(long delayMs, double errorRate, double declineRate) {
}
