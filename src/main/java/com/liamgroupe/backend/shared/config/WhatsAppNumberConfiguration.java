package com.liamgroupe.backend.shared.config;

import com.liamgroupe.backend.shared.util.WhatsAppLinkBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class WhatsAppNumberConfiguration {

    WhatsAppNumberConfiguration(@Value("${liam.whatsapp.shop.number:}") String shopNumber,
            @Value("${liam.whatsapp.restaurant.number:}") String restaurantNumber) {
        String shop = WhatsAppLinkBuilder.normalizePhoneNumber(shopNumber);
        String restaurant = WhatsAppLinkBuilder.normalizePhoneNumber(restaurantNumber);
        if (!shop.isEmpty() && shop.equals(restaurant)) {
            throw new IllegalStateException("Les numéros WhatsApp de la boutique et du restaurant doivent être distincts.");
        }
    }
}
