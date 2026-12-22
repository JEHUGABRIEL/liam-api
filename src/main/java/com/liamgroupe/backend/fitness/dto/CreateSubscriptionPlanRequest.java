package com.liamgroupe.backend.fitness.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateSubscriptionPlanRequest(
        @NotBlank @Size(max = 100) String name,
        String description,
        @NotNull @Positive Integer durationDays,
        @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal price
) {
}
