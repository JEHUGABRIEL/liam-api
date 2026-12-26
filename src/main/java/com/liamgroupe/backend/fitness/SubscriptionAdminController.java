package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CancelSubscriptionRequest;
import com.liamgroupe.backend.fitness.dto.UserSubscriptionAdminResponse;
import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/fitness/subscriptions")
public class SubscriptionAdminController {

    private final SubscriptionService subscriptions;

    public SubscriptionAdminController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @GetMapping
    public Page<UserSubscriptionAdminResponse> listSubscriptions(
            @RequestParam(required = false) SubscriptionStatus status,
            @RequestParam(required = false) Long planId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return subscriptions.listSubscriptions(status, planId, userId, PageRequest.of(page, size));
    }

    @GetMapping("/{id}")
    public UserSubscriptionAdminResponse getSubscription(@PathVariable Long id) {
        return subscriptions.getSubscription(id);
    }

    @PatchMapping("/{id}/cancel")
    public UserSubscriptionAdminResponse cancelSubscription(@PathVariable Long id,
            @Valid @RequestBody(required = false) CancelSubscriptionRequest request) {
        return subscriptions.cancelSubscription(id, request == null ? null : request.reason());
    }
}
