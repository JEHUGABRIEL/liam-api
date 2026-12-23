package com.liamgroupe.backend.fitness.dto;

import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UserSubscriptionResponse(
        Long id,
        Long planId,
        String planName,
        BigDecimal planPrice,
        LocalDate startDate,
        LocalDate endDate,
        SubscriptionStatus status
) {
}
