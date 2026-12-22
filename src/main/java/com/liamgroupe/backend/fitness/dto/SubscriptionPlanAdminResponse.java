package com.liamgroupe.backend.fitness.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionPlanAdminResponse(
        Long id,
        String name,
        String description,
        int durationDays,
        BigDecimal price,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
