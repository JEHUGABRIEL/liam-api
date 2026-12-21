package com.liamgroupe.backend.shop.dto;

import com.liamgroupe.backend.shop.entity.ShopOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ShopOrderPublicResponse(
        String orderNo,
        ShopOrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<Item> items
) {
    public record Item(String productName, int quantity, BigDecimal unitPrice) {
    }
}
