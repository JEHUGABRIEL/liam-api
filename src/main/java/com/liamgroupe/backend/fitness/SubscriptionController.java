package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionRequest;
import com.liamgroupe.backend.fitness.dto.UserSubscriptionResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fitness/subscriptions")
public class SubscriptionController {

    private final SubscriptionService subscriptions;

    public SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserSubscriptionResponse create(@Valid @RequestBody CreateSubscriptionRequest request) {
        return subscriptions.createSubscription(request);
    }
}
