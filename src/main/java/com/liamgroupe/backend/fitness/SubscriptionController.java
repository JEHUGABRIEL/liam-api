package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionRequest;
import com.liamgroupe.backend.fitness.dto.UserSubscriptionResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    @GetMapping("/my")
    public UserSubscriptionResponse getMyActiveSubscription() {
        return subscriptions.getMyActiveSubscription();
    }

    @GetMapping("/my/history")
    public Page<UserSubscriptionResponse> getMySubscriptionHistory(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return subscriptions.getMySubscriptionHistory(PageRequest.of(page, size));
    }
}
