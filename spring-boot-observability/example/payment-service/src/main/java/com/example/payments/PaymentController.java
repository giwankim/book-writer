package com.example.payments;

import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final FaultController faults;

    PaymentController(FaultController faults) {
        this.faults = faults;
    }

    record PaymentRequest(String orderId, String method) {
    }

    record PaymentResponse(String orderId, String status) {
    }

    @PostMapping("/payments")
    PaymentResponse pay(@RequestBody PaymentRequest request) throws InterruptedException {
        Faults now = faults.current();
        Thread.sleep(now.delayMs());
        if (happens(now.errorRate())) {
            throw new IllegalStateException("simulated payment failure");
        }
        String status = happens(now.declineRate()) ? "DECLINED" : "APPROVED";
        log.info("Payment for order {}: {}", request.orderId(), status);
        return new PaymentResponse(request.orderId(), status);
    }

    private static boolean happens(double probability) {
        return ThreadLocalRandom.current().nextDouble() < probability;
    }
}
