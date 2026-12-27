package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionPlanRequest;
import com.liamgroupe.backend.fitness.dto.SubscriptionPlanAdminResponse;
import com.liamgroupe.backend.fitness.dto.TogglePlanActiveRequest;
import com.liamgroupe.backend.fitness.dto.UpdateSubscriptionPlanRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/fitness/plans")
public class SubscriptionPlanAdminController {

    private final SubscriptionPlanService plans;

    public SubscriptionPlanAdminController(SubscriptionPlanService plans) {
        this.plans = plans;
    }

    @GetMapping
    public List<SubscriptionPlanAdminResponse> list() {
        return plans.listAdmin();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionPlanAdminResponse create(@Valid @RequestBody CreateSubscriptionPlanRequest request) {
        return plans.create(request);
    }

    @PutMapping("/{id}")
    public SubscriptionPlanAdminResponse update(@PathVariable Long id,
            @Valid @RequestBody UpdateSubscriptionPlanRequest request) {
        return plans.update(id, request);
    }

    @PatchMapping("/{id}/active")
    public SubscriptionPlanAdminResponse setActive(@PathVariable Long id, @Valid @RequestBody TogglePlanActiveRequest request) {
        return plans.setActive(id, request.active());
    }
}
