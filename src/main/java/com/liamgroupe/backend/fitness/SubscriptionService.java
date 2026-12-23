package com.liamgroupe.backend.fitness;

import com.liamgroupe.backend.fitness.dto.CreateSubscriptionRequest;
import com.liamgroupe.backend.fitness.dto.UserSubscriptionResponse;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;

@Service
public class SubscriptionService {

    private static final ZoneId BANGUI = ZoneId.of("Africa/Bangui");
    private static final String ACTIVE_CONFLICT = "Un abonnement actif existe déjà. Annulez-le ou attendez son expiration.";

    private final CurrentUserProvider currentUser;
    private final SubscriptionPlanRepository plans;
    private final UserSubscriptionRepository subscriptions;
    private final Clock clock;

    @Autowired
    public SubscriptionService(CurrentUserProvider currentUser, SubscriptionPlanRepository plans,
            UserSubscriptionRepository subscriptions) {
        this(currentUser, plans, subscriptions, Clock.systemUTC());
    }

    SubscriptionService(CurrentUserProvider currentUser, SubscriptionPlanRepository plans,
            UserSubscriptionRepository subscriptions, Clock clock) {
        this.currentUser = currentUser;
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    @Transactional
    public UserSubscriptionResponse createSubscription(CreateSubscriptionRequest request) {
        var userId = currentUser.requireCurrentUserId();
        var plan = plans.findActiveForSubscription(request.planId())
                .orElseThrow(() -> new BusinessRuleException("La formule d’abonnement est introuvable ou inactive."));
        if (subscriptions.findByUserIdAndStatus(userId, ACTIVE).isPresent()) {
            throw new ConflictException(ACTIVE_CONFLICT);
        }

        var start = LocalDate.ofInstant(clock.instant(), BANGUI);
        var subscription = new UserSubscription(userId, plan, start, start.plusDays(plan.getDurationDays()));
        UserSubscription saved;
        try {
            saved = subscriptions.saveAndFlush(subscription);
        } catch (DataIntegrityViolationException error) {
            if (isActiveSubscriptionConflict(error)) {
                throw new ConflictException(ACTIVE_CONFLICT);
            }
            throw error;
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public UserSubscriptionResponse getMyActiveSubscription() {
        var userId = currentUser.requireCurrentUserId();
        return subscriptions.findByUserIdAndStatus(userId, ACTIVE)
                .map(SubscriptionService::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("NO_ACTIVE_SUBSCRIPTION", "Aucun abonnement actif."));
    }

    @Transactional(readOnly = true)
    public Page<UserSubscriptionResponse> getMySubscriptionHistory(Pageable pageable) {
        var userId = currentUser.requireCurrentUserId();
        if (pageable.isUnpaged() || pageable.getPageSize() > 100 || pageable.getOffset() > Integer.MAX_VALUE) {
            throw new ValidationException("La page doit être valide et la taille comprise entre 1 et 100.");
        }
        return subscriptions.findByUserIdOrderByCreatedAtDesc(userId, pageable).map(SubscriptionService::toResponse);
    }

    private static UserSubscriptionResponse toResponse(UserSubscription subscription) {
        return new UserSubscriptionResponse(subscription.getId(), subscription.getPlan().getId(), subscription.getPlanName(),
                subscription.getPlanPrice(), subscription.getStartDate(), subscription.getEndDate(), subscription.getStatus());
    }

    private static boolean isActiveSubscriptionConflict(DataIntegrityViolationException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint) {
                return "23505".equals(constraint.getSQLState())
                        && "idx_user_subscription_one_active".equals(constraint.getConstraintName());
            }
        }
        return false;
    }
}
