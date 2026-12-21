package com.liamgroupe.backend.restaurant.dto;

import java.math.BigDecimal;

public record GuestRestaurantOrderResponse(String orderNo, String whatsappUrl, BigDecimal totalAmount) {
}
