package com.liamgroupe.backend.fitness.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class SubscriptionExpirationScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionExpirationScheduler.class);

    private final SubscriptionExpirationService subscriptions;

    SubscriptionExpirationScheduler(SubscriptionExpirationService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Scheduled(cron = "0 10 2 * * *", zone = SubscriptionExpirationService.TIME_ZONE)
    public void expireSubscriptions() {
        String traceId = MDC.get("traceId");
        if (traceId != null) {
            expireSubscriptions(traceId);
            return;
        }
        String jobTraceId = UUID.randomUUID().toString();
        try (MDC.MDCCloseable ignored = MDC.putCloseable("traceId", jobTraceId)) {
            expireSubscriptions(jobTraceId);
        }
    }

    private void expireSubscriptions(String traceId) {
        LOGGER.info("Fitness subscription expiration task started traceId={}", traceId);
        try {
            var ids = subscriptions.expireSubscriptions(Instant.now());
            LOGGER.info("Expired {} fitness subscriptions ids={} traceId={}", ids.size(), ids, traceId);
        } catch (RuntimeException error) {
            LOGGER.error("Fitness subscription expiration task failed traceId={}", traceId, error);
        }
    }
}
