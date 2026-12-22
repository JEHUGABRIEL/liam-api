package com.liamgroupe.backend.fitness.dto;

import java.math.BigDecimal;

public record SubscriptionPlanResponse(Long id, String name, String description, int durationDays, BigDecimal price) {
}
