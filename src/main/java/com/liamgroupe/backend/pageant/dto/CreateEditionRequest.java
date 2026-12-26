package com.liamgroupe.backend.pageant.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateEditionRequest(
        @NotNull @Min(2020) @Max(2100) Integer year,
        @NotBlank @Size(max = 200) String title,
        LocalDate registrationDeadline
) {
}
