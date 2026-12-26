package com.liamgroupe.backend.pageant.dto;

import java.time.Instant;
import java.time.LocalDate;

public record PageantEditionAdminResponse(
        Long id,
        int year,
        String title,
        LocalDate registrationDeadline,
        boolean registrationOpen,
        Instant createdAt,
        Instant updatedAt
) {
}
