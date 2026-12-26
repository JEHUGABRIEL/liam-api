package com.liamgroupe.backend.pageant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateEditionRequest(
        @NotBlank @Size(max = 200) String title,
        LocalDate registrationDeadline
) {
}
