package com.liamgroupe.backend.fitness.scheduler;

import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;

@Service
class SubscriptionExpirationService {

    static final String TIME_ZONE = "Africa/Bangui";

    private final UserSubscriptionRepository subscriptions;

    SubscriptionExpirationService(UserSubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Transactional
    public List<Long> expireSubscriptions(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneId.of(TIME_ZONE));
        LocalDateTime updatedAt = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        var candidates = subscriptions.findByStatusAndEndDateBefore(ACTIVE, today).stream()
                .map(UserSubscription::getId)
                .sorted(Comparator.naturalOrder())
                .toList();

        List<Long> expired = new ArrayList<>();
        for (Long id : candidates) {
            if (subscriptions.expireIfOverdue(id, today, updatedAt) == 1) {
                expired.add(id);
            }
        }
        return List.copyOf(expired);
    }
}
