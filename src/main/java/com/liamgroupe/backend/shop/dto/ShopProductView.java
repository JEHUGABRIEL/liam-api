package com.liamgroupe.backend.shop.dto;

import java.math.BigDecimal;

public record ShopProductView(Long id, String name, String description, BigDecimal price, String imageUrl,
        String slug, String category, String domain, boolean active) {
}
