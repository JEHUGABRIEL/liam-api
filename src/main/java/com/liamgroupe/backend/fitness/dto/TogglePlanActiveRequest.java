package com.liamgroupe.backend.fitness.dto;

import jakarta.validation.constraints.NotNull;

public record TogglePlanActiveRequest(@NotNull Boolean active) {
}
