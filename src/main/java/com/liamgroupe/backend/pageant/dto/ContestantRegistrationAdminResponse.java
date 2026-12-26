package com.liamgroupe.backend.pageant.dto;

import com.liamgroupe.backend.pageant.entity.RegistrationStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ContestantRegistrationAdminResponse(
        Long id,
        Long editionId,
        UUID userId,
        String fullName,
        String email,
        String phone,
        LocalDate birthDate,
        String city,
        String motivation,
        String photoUrl,
        RegistrationStatus status,
        String rejectionReason,
        Instant createdAt
) {
}
