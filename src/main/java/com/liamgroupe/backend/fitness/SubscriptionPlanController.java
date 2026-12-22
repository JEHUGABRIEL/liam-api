package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.SubscriptionPlanResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/fitness/plans")
public class SubscriptionPlanController {

    private final SubscriptionPlanService plans;

    public SubscriptionPlanController(SubscriptionPlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    public List<SubscriptionPlanResponse> listActive() {
        return plans.listActive();
    }
}
