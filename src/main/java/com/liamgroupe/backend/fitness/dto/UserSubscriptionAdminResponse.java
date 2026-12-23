package com.liamgroupe.backend.fitness.dto;

import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record UserSubscriptionAdminResponse(
        Long id,
        UUID userId,
        Long planId,
        String planName,
        BigDecimal planPrice,
        LocalDate startDate,
        LocalDate endDate,
        SubscriptionStatus status,
        Instant createdAt
) {
}
