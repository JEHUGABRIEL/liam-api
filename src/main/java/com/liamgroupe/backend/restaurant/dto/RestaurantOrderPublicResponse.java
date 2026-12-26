package com.liamgroupe.backend.restaurant.dto;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RestaurantOrderPublicResponse(
        String orderNo,
        RestaurantOrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<Item> items
) {
    public record Item(String itemName, int quantity, BigDecimal unitPrice) {
    }
}
