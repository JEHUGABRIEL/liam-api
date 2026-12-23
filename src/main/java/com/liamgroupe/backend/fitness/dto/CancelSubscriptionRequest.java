package com.liamgroupe.backend.fitness.dto;

import jakarta.validation.constraints.Size;

public record CancelSubscriptionRequest(@Size(max = 500) String reason) {
}
