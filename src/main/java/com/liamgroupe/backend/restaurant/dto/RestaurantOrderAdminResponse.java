package com.liamgroupe.backend.restaurant.dto;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RestaurantOrderAdminResponse(
        Long id,
        String orderNo,
        UUID userId,
        String guestName,
        String guestPhone,
        String tableNumber,
        RestaurantOrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<Item> items
) {
    public record Item(Long menuItemId, String itemName, int quantity, BigDecimal unitPrice) {
    }
}
