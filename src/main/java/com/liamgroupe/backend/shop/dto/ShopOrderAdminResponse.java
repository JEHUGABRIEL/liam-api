package com.liamgroupe.backend.shop.dto;

import com.liamgroupe.backend.shop.entity.ShopOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShopOrderAdminResponse(
        Long id,
        String orderNo,
        UUID userId,
        String guestName,
        String guestPhone,
        ShopOrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<Item> items
) {
    public record Item(Long productId, String productName, int quantity, BigDecimal unitPrice) {
    }
}
