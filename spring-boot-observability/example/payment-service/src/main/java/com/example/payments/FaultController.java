package com.example.payments;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// A teaching device. Never ship an endpoint like this.
@RestController
@RequestMapping("/faults")
class FaultController {

    private volatile Faults current = new Faults(0, 0.0, 0.0);

    @GetMapping
    Faults current() {
        return current;
    }

    @PutMapping
    Faults change(@RequestBody Faults faults) {
        current = faults;
        return current;
    }
}
