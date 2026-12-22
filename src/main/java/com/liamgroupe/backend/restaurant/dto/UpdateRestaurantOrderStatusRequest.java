package com.liamgroupe.backend.restaurant.dto;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateRestaurantOrderStatusRequest(@NotNull RestaurantOrderStatus status) {
}
