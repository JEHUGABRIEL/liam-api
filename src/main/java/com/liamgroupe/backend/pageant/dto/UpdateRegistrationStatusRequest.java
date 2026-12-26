package com.liamgroupe.backend.pageant.dto;

import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateRegistrationStatusRequest(@NotNull RegistrationStatus status, String rejectionReason) {
}
