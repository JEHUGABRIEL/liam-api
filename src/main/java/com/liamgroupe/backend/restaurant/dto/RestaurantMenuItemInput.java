package com.liamgroupe.backend.restaurant.dto;

import com.liamgroupe.backend.restaurant.entity.MenuItemCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RestaurantMenuItemInput(
        @NotBlank @Size(max = 200) String name,
        String description,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
        @Size(max = 500) String imageUrl,
        @NotNull MenuItemCategory category,
        Boolean available
) {
}
