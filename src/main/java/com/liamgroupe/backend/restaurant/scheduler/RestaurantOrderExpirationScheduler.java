package com.liamgroupe.backend.restaurant.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
public class RestaurantOrderExpirationScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(RestaurantOrderExpirationScheduler.class);

    private final RestaurantOrderExpirationService orders;
    private final long expirationHours;

    public RestaurantOrderExpirationScheduler(RestaurantOrderExpirationService orders,
            @Value("${liam.restaurant.guest-order.expiration-hours}") long expirationHours) {
        if (expirationHours < 1) {
            throw new IllegalArgumentException("liam.restaurant.guest-order.expiration-hours doit être positif.");
        }
        this.orders = orders;
        this.expirationHours = expirationHours;
    }

    @Scheduled(cron = "0 5 2 * * *", zone = "Africa/Bangui")
    public void expireGuestOrders() {
        String traceId = MDC.get("traceId");
        if (traceId != null) {
            expireGuestOrders(traceId);
            return;
        }
        String jobTraceId = UUID.randomUUID().toString();
        try (MDC.MDCCloseable ignored = MDC.putCloseable("traceId", jobTraceId)) {
            expireGuestOrders(jobTraceId);
        }
    }

    private void expireGuestOrders(String traceId) {
        LOGGER.info("Restaurant order expiration task started traceId={}", traceId);
        try {
            var orderNumbers = orders.cancelExpiredGuestOrders(LocalDateTime.now(ZoneOffset.UTC), expirationHours);
            LOGGER.info("Cancelled {} expired restaurant orders orderNos={} traceId={}",
                    orderNumbers.size(), orderNumbers, traceId);
        } catch (RuntimeException error) {
            LOGGER.error("Restaurant order expiration task failed traceId={}", traceId, error);
        }
    }
}
