package com.liamgroupe.backend.pageant.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

import java.time.LocalDate;
import java.util.Locale;

public record ContestantRegistrationRequest(
        @NotBlank @Size(max = 200) String fullName,
        @Email @Size(max = 200) String email,
        @NotBlank @Pattern(regexp = ContestantRegistrationRequest.PHONE_PATTERN) String phone,
        @NotNull LocalDate birthDate,
        @NotBlank @Size(max = 100) String city,
        @Size(max = 2000) String motivation,
        @URL(protocol = "https") @Size(max = 500) String photoUrl
) {
    public static final String PHONE_PATTERN = "^\\+?[0-9\\s\\-]{8,20}$";

    public ContestantRegistrationRequest {
        email = email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
