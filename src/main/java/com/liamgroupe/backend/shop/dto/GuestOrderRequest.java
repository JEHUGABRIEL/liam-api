package com.liamgroupe.backend.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record GuestOrderRequest(
        @NotEmpty List<@NotNull @Valid Item> items,
        @NotBlank @Size(max = 100) String guestName,
        @NotBlank
        @Size(max = 20)
        @Pattern(regexp = "^(?=(?:[^0-9]*[0-9]){8})\\+?[0-9\\s-]{8,20}$",
                message = "Le numéro de téléphone doit contenir au moins 8 chiffres.")
        String guestPhone
) {
    public record Item(@NotNull Long productId, @NotNull @Positive Integer quantity) {
    }
}
