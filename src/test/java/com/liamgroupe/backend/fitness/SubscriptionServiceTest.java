package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionRequest;
import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SubscriptionServiceTest {

    private static final UUID USER_ID = UUID.fromString("807717a4-df35-483e-b9d1-90017bb040ca");
    private static final LocalDate START = LocalDate.of(2025, 1, 15);
    private static final BigDecimal PRICE = new BigDecimal("25000.00");
    private static final CreateSubscriptionRequest REQUEST = new CreateSubscriptionRequest(1L);
    private static final String ACTIVE_CONFLICT = "Un abonnement actif existe déjà. Annulez-le ou attendez son expiration.";

    private final CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final UserSubscriptionRepository subscriptions = mock(UserSubscriptionRepository.class);
    private final SubscriptionPlan plan = new SubscriptionPlan("Mensuel", null, 30, PRICE);
    private final SubscriptionService service = new SubscriptionService(currentUser, plans, subscriptions,
            Clock.fixed(Instant.parse("2025-01-14T23:30:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void authenticate() {
        when(currentUser.requireCurrentUserId()).thenReturn(USER_ID);
        ReflectionTestUtils.setField(plan, "id", REQUEST.planId());
    }

    @Test
    void createsAnActiveSubscriptionWithTheBanguiDateAndPlanSnapshot() {
        givenAvailablePlan();
        when(subscriptions.saveAndFlush(any(UserSubscription.class))).thenAnswer(call -> {
            UserSubscription subscription = call.getArgument(0);
            assertThat(subscription.getUserId()).isEqualTo(USER_ID);
            ReflectionTestUtils.setField(subscription, "id", 42L);
            return subscription;
        });

        var result = service.createSubscription(REQUEST);

        assertThat(result.id()).isEqualTo(42L);
        assertThat(result.planId()).isEqualTo(1L);
        assertThat(result.planName()).isEqualTo("Mensuel");
        assertThat(result.planPrice()).isEqualByComparingTo(PRICE);
        assertThat(result.startDate()).isEqualTo(START);
        assertThat(result.endDate()).isEqualTo(LocalDate.of(2025, 2, 14));
        assertThat(result.status()).isEqualTo(ACTIVE);
        verify(subscriptions).findByUserIdAndStatus(USER_ID, ACTIVE);
    }

    @Test
    void rejectsAnUnknownOrInactivePlan() {
        when(plans.findActiveForSubscription(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createSubscription(REQUEST)).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("introuvable ou inactive");
        verifyNoInteractions(subscriptions);
    }

    @Test
    void rejectsAnExistingActiveSubscriptionBeforeInserting() {
        givenAvailablePlan();
        when(subscriptions.findByUserIdAndStatus(USER_ID, ACTIVE))
                .thenReturn(Optional.of(new UserSubscription(USER_ID, plan, START, START.plusDays(30))));

        assertThatThrownBy(() -> service.createSubscription(REQUEST)).isInstanceOf(ConflictException.class)
                .hasMessage(ACTIVE_CONFLICT);
        verify(subscriptions, never()).saveAndFlush(any(UserSubscription.class));
    }

    @ParameterizedTest
    @EnumSource(value = SubscriptionStatus.class, names = {"EXPIRED", "CANCELLED"})
    void createsANewSubscriptionDespiteAPreviousInactiveOne(SubscriptionStatus previousStatus) {
        givenAvailablePlan();
        var previous = new UserSubscription(USER_ID, plan, START.minusMonths(2), START.minusMonths(1));
        previous.setStatus(previousStatus);
        ReflectionTestUtils.setField(previous, "id", 41L);
        when(subscriptions.findByUserIdAndStatus(eq(USER_ID), any(SubscriptionStatus.class)))
                .thenAnswer(call -> Optional.of(previous).filter(item -> item.getStatus() == call.getArgument(1)));
        when(subscriptions.saveAndFlush(any(UserSubscription.class))).thenAnswer(call -> {
            UserSubscription subscription = call.getArgument(0);
            ReflectionTestUtils.setField(subscription, "id", 42L);
            return subscription;
        });

        var result = service.createSubscription(REQUEST);

        assertThat(result.id()).isNotEqualTo(previous.getId()).isEqualTo(42L);
        assertThat(result.status()).isEqualTo(ACTIVE);
        assertThat(previous.getStatus()).isEqualTo(previousStatus);
        verify(subscriptions).findByUserIdAndStatus(USER_ID, ACTIVE);
    }

    @Test
    void translatesOnlyTheActiveSubscriptionUniqueIndexConflict() {
        givenAvailablePlan();
        var unique = new DataIntegrityViolationException("Échec de l’insertion",
                new ConstraintViolationException("Contrainte", new SQLException("Contrainte", "23505"),
                        "idx_user_subscription_one_active"));
        var other = new DataIntegrityViolationException("Autre contrainte",
                new ConstraintViolationException("Contrainte", new SQLException("Contrainte", "23514"),
                        "chk_user_subscription_dates"));
        when(subscriptions.saveAndFlush(any(UserSubscription.class))).thenThrow(unique, other);

        assertThatThrownBy(() -> service.createSubscription(REQUEST)).isInstanceOf(ConflictException.class)
                .hasMessage(ACTIVE_CONFLICT);
        assertThatThrownBy(() -> service.createSubscription(REQUEST)).isSameAs(other);
    }

    private void givenAvailablePlan() {
        when(plans.findActiveForSubscription(1L)).thenReturn(Optional.of(plan));
    }
}
