package com.liamgroupe.backend.restaurant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record GuestRestaurantOrderRequest(
        @NotEmpty List<@NotNull @Valid Item> items,
        @NotBlank @Size(max = 100) String guestName,
        @NotBlank @Size(max = 20)
        @Pattern(regexp = "^(?=(?:[^0-9]*[0-9]){8})\\+?[0-9\\s-]{8,20}$",
                message = "Le numéro de téléphone doit contenir au moins 8 chiffres.")
        String guestPhone,
        @Size(max = 10) String tableNumber
) {
    public GuestRestaurantOrderRequest {
        tableNumber = tableNumber == null || tableNumber.isBlank() ? null : tableNumber.strip();
    }

    public record Item(@NotNull Long menuItemId, @NotNull @Positive Integer quantity) {
    }
}
