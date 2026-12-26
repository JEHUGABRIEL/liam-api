package com.liamgroupe.backend.shop.dto;

import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull ShopOrderStatus status) {
}
