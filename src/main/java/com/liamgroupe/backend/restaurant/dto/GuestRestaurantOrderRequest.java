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
        @NotBlank @Size(max = 100)
        @Pattern(regexp = GuestRestaurantOrderRequest.SINGLE_LINE, message = "Les retours à la ligne sont interdits.")
        String guestName,
        @NotBlank @Size(max = 20)
        @Pattern(regexp = "^(?=(?:[^0-9]*[0-9]){8})\\+?[0-9 \\t-]{8,20}$",
                message = "Le numéro de téléphone doit contenir au moins 8 chiffres.")
        String guestPhone,
        @Size(max = 10)
        @Pattern(regexp = GuestRestaurantOrderRequest.SINGLE_LINE, message = "Les retours à la ligne sont interdits.")
        String tableNumber
) {
    private static final String SINGLE_LINE = "[^\\r\\n\\x0B\\f\\x85\\u2028\\u2029]*";

    public GuestRestaurantOrderRequest {
        if (tableNumber != null) {
            tableNumber = tableNumber.replaceAll("\\A\\h+|\\h+\\z", "");
            if (tableNumber.isEmpty()) {
                tableNumber = null;
            }
        }
    }

    public record Item(@NotNull Long menuItemId, @NotNull @Positive Integer quantity) {
    }
}
