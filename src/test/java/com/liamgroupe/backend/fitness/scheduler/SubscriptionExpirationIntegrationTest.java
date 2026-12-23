package com.liamgroupe.backend.fitness.scheduler;

import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.CANCELLED;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.EXPIRED;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
class SubscriptionExpirationIntegrationTest {

    private static final Instant NOW = Instant.parse("2025-01-14T23:30:00Z");
    private static final LocalDate TODAY_BANGUI = LocalDate.of(2025, 1, 15);

    @Autowired
    private SubscriptionExpirationService service;
    @Autowired
    private UserSubscriptionRepository subscriptions;
    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactions;

    private SubscriptionPlan plan;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void createPlan() {
        plan = plans.saveAndFlush(new SubscriptionPlan("Mensuel", null, 30, new BigDecimal("25000.00")));
    }

    @AfterEach
    void cleanUp() {
        if (plan != null) {
            jdbc.update("DELETE FROM user_subscription WHERE plan_id = ?", plan.getId());
            plans.deleteById(plan.getId());
        }
    }

    @Test
    void expiresOnlyOverdueActiveSubscriptionsUsingTheBanguiDateAndDoesNotRepeatTheUpdate() {
        var overdue = save(ACTIVE, TODAY_BANGUI.minusDays(1));
        var finalDay = save(ACTIVE, TODAY_BANGUI);
        var future = save(ACTIVE, TODAY_BANGUI.plusDays(1));
        var cancelled = save(CANCELLED, TODAY_BANGUI.minusDays(1));
        var alreadyExpired = save(EXPIRED, TODAY_BANGUI.minusDays(1));
        var alreadyExpiredTimestamp = reload(alreadyExpired).getUpdatedAt();

        assertThat(service.expireSubscriptions(NOW)).containsExactly(overdue.getId());

        var firstRun = reload(overdue);
        assertThat(firstRun.getStatus()).isEqualTo(EXPIRED);
        assertThat(firstRun.getUpdatedAt()).isEqualTo(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(reload(finalDay).getStatus()).isEqualTo(ACTIVE);
        assertThat(reload(future).getStatus()).isEqualTo(ACTIVE);
        assertThat(reload(cancelled).getStatus()).isEqualTo(CANCELLED);
        assertThat(reload(alreadyExpired).getStatus()).isEqualTo(EXPIRED);

        assertThat(service.expireSubscriptions(NOW.plusSeconds(60))).isEmpty();
        assertThat(reload(overdue).getUpdatedAt()).isEqualTo(firstRun.getUpdatedAt());
        assertThat(reload(alreadyExpired).getUpdatedAt()).isEqualTo(alreadyExpiredTimestamp);
        subscriptions.saveAndFlush(new UserSubscription(overdue.getUserId(), plan, TODAY_BANGUI, TODAY_BANGUI.plusDays(30)));
        assertThat(subscriptions.findByUserIdAndStatus(overdue.getUserId(), ACTIVE)).isPresent();
    }

    @Test
    void doesNotOverwriteACancellationBetweenSelectionAndUpdate() {
        var candidate = save(ACTIVE, TODAY_BANGUI.minusDays(1));
        jdbc.update("UPDATE user_subscription SET status = 'CANCELLED' WHERE id = ?", candidate.getId());

        var updates = new TransactionTemplate(transactions).execute(status -> subscriptions.expireIfOverdue(
                candidate.getId(), TODAY_BANGUI, LocalDateTime.ofInstant(NOW, ZoneOffset.UTC)));

        assertThat(updates).isZero();
        assertThat(reload(candidate).getStatus()).isEqualTo(CANCELLED);
    }

    private UserSubscription save(SubscriptionStatus status, LocalDate endDate) {
        var subscription = new UserSubscription(UUID.randomUUID(), plan, endDate.minusDays(30), endDate);
        subscription.setStatus(status);
        return subscriptions.saveAndFlush(subscription);
    }

    private UserSubscription reload(UserSubscription subscription) {
        return subscriptions.findById(subscription.getId()).orElseThrow();
    }
}
