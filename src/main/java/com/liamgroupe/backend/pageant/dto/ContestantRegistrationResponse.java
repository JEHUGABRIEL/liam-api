package com.liamgroupe.backend.pageant.dto;

import com.liamgroupe.backend.pageant.entity.RegistrationStatus;

public record ContestantRegistrationResponse(Long registrationId, RegistrationStatus status) {
}
