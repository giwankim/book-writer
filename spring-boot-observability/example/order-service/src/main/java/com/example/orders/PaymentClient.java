package com.example.orders;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class PaymentClient {

    private final RestClient rest;
    private final ObservationRegistry observations;

    PaymentClient(RestClient.Builder builder, ObservationRegistry observations,
                  @Value("${payment.base-url}") String baseUrl) {
        this.rest = builder.baseUrl(baseUrl).build();
        this.observations = observations;
    }

    PaymentStatus charge(Order order) {
        return Observation.createNotStarted("order.payment", observations)
                .lowCardinalityKeyValue("payment.method", order.paymentMethod().name().toLowerCase())
                .highCardinalityKeyValue("order.id", order.id())
                .observe(() -> rest.post()
                        .uri("/payments")
                        .body(new PaymentRequest(order.id(), order.paymentMethod()))
                        .retrieve()
                        .body(PaymentResponse.class)
                        .status());
    }
}
