package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionPlanRequest;
import com.liamgroupe.backend.fitness.dto.SubscriptionPlanAdminResponse;
import com.liamgroupe.backend.fitness.dto.SubscriptionPlanResponse;
import com.liamgroupe.backend.fitness.dto.UpdateSubscriptionPlanRequest;
import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

@Service
public class SubscriptionPlanService {

    private final SubscriptionPlanRepository plans;

    public SubscriptionPlanService(SubscriptionPlanRepository plans) {
        this.plans = plans;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> listActive() {
        return plans.findByActiveTrue().stream()
                .sorted(Comparator.comparing(SubscriptionPlan::getId))
                .map(plan -> new SubscriptionPlanResponse(
                        plan.getId(), plan.getName(), plan.getDescription(), plan.getDurationDays(), plan.getPrice()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanAdminResponse> listAdmin() {
        return plans.findAll(Sort.by("id")).stream().map(SubscriptionPlanService::toAdminResponse).toList();
    }

    @Transactional
    public SubscriptionPlanAdminResponse create(CreateSubscriptionPlanRequest request) {
        var plan = new SubscriptionPlan(request.name(), request.description(), request.durationDays(), request.price());
        return toAdminResponse(plans.saveAndFlush(plan));
    }

    @Transactional
    public SubscriptionPlanAdminResponse update(Long id, UpdateSubscriptionPlanRequest request) {
        var plan = findPlanForUpdate(id);
        plan.setName(request.name());
        plan.setDescription(request.description());
        plan.setDurationDays(request.durationDays());
        plan.setPrice(request.price());
        plans.flush();
        return toAdminResponse(plan);
    }

    @Transactional
    public SubscriptionPlanAdminResponse setActive(Long id, boolean active) {
        var plan = findPlanForUpdate(id);
        plan.setActive(active);
        plans.flush();
        return toAdminResponse(plan);
    }

    private SubscriptionPlan findPlanForUpdate(Long id) {
        return plans.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Formule d’abonnement introuvable"));
    }

    private static SubscriptionPlanAdminResponse toAdminResponse(SubscriptionPlan plan) {
        return new SubscriptionPlanAdminResponse(plan.getId(), plan.getName(), plan.getDescription(),
                plan.getDurationDays(), plan.getPrice(), plan.isActive(),
                plan.getCreatedAt().toInstant(ZoneOffset.UTC), plan.getUpdatedAt().toInstant(ZoneOffset.UTC));
    }
}
