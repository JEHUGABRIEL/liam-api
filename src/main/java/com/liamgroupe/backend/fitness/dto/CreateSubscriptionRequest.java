package com.liamgroupe.backend.fitness.dto;

import jakarta.validation.constraints.NotNull;

public record CreateSubscriptionRequest(@NotNull Long planId) {
}
