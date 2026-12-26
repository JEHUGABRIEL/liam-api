package com.liamgroupe.backend.restaurant.dto;

import com.liamgroupe.backend.restaurant.entity.MenuItemCategory;

import java.math.BigDecimal;

public record RestaurantMenuItemView(Long id, String name, String description, BigDecimal price, String imageUrl,
        MenuItemCategory category, boolean available) {
}
