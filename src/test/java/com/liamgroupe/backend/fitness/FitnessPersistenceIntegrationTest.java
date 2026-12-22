package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.CANCELLED;
import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.EXPIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@Transactional
class FitnessPersistenceIntegrationTest {

    private static final LocalDate START = LocalDate.of(2025, 1, 15);
    private static final LocalDate END = START.plusDays(29);

    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private UserSubscriptionRepository subscriptions;
    @Autowired
    private EntityManager entityManager;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @Test
    void retainsPlanTermsAndKeepsInactiveSubscriptionsInHistory() {
        var plan = savePlan();
        var userId = UUID.randomUUID();
        assertThat(plans.findByIdAndActiveTrue(plan.getId())).isPresent();
        assertThat(plans.findByActiveTrue()).extracting(SubscriptionPlan::getId).contains(plan.getId());

        var previous = new UserSubscription(userId, plan, START.minusMonths(2), END.minusMonths(2));
        previous.setStatus(EXPIRED);
        subscriptions.save(previous);
        var cancelled = new UserSubscription(userId, plan, START.minusMonths(1), END.minusMonths(1));
        cancelled.setStatus(CANCELLED);
        subscriptions.save(cancelled);
        var active = subscriptions.save(new UserSubscription(userId, plan, START, END));

        plan.setName("Mois GFitness révisé");
        plan.setPrice(new BigDecimal("18000.00"));
        plan.setActive(false);
        plans.flush();
        entityManager.createNativeQuery("""
                UPDATE user_subscription SET created_at = TIMESTAMP '2025-01-01 00:00:00'
                WHERE id = :previous OR id = :cancelled
                """).setParameter("previous", previous.getId()).setParameter("cancelled", cancelled.getId()).executeUpdate();
        entityManager.clear();

        var saved = subscriptions.findByUserIdAndStatus(userId, ACTIVE).orElseThrow();
        assertThat(saved.getId()).isEqualTo(active.getId());
        assertThat(saved.getPlanName()).isEqualTo("Mois GFitness");
        assertThat(saved.getPlanPrice()).isEqualByComparingTo("15000.00");
        assertThat(saved.getPlan().getName()).isEqualTo("Mois GFitness révisé");
        assertThat(plans.findByIdAndActiveTrue(plan.getId())).isEmpty();
        assertThat(subscriptions.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 3)))
                .extracting(UserSubscription::getId).containsExactly(active.getId(), cancelled.getId(), previous.getId());
        assertThat(subscriptions.findByStatus(ACTIVE, PageRequest.of(0, 20)))
                .extracting(UserSubscription::getId).contains(active.getId());
        assertThat(subscriptions.findByStatusAndEndDateBefore(ACTIVE, END))
                .extracting(UserSubscription::getId).doesNotContain(active.getId());
        assertThat(subscriptions.findByStatusAndEndDateBefore(ACTIVE, END.plusDays(1)))
                .extracting(UserSubscription::getId).contains(active.getId());
    }

    @Test
    void enforcesOneActiveSubscriptionPerUserAcrossPlans() {
        var firstPlan = savePlan();
        var secondPlan = plans.save(new SubscriptionPlan("Semaine", null, 7, new BigDecimal("5000.00")));
        var userId = UUID.randomUUID();
        subscriptions.saveAndFlush(new UserSubscription(userId, firstPlan, START, END));
        subscriptions.saveAndFlush(new UserSubscription(UUID.randomUUID(), firstPlan, START, END));

        assertThatThrownBy(() -> subscriptions.saveAndFlush(new UserSubscription(userId, secondPlan, START, END)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("idx_user_subscription_one_active");
    }

    private SubscriptionPlan savePlan() {
        return plans.saveAndFlush(new SubscriptionPlan("Mois GFitness", null, 30, new BigDecimal("15000.00")));
    }
}
