package com.liamgroupe.backend.pageant.dto;

import java.time.LocalDate;

public record PageantEditionPublicResponse(
        Long id,
        int year,
        String title,
        LocalDate registrationDeadline,
        boolean registrationOpen
) {
}
