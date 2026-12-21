package com.liamgroupe.backend.shop.dto;

import java.math.BigDecimal;

public record GuestOrderResponse(String orderNo, String whatsappUrl, BigDecimal totalAmount) {
}
