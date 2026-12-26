package com.liamgroupe.backend.fitness.repository;

import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {

    /** Use with ACTIVE, the only status guaranteed unique per user. */
    Optional<UserSubscription> findByUserIdAndStatus(UUID userId, SubscriptionStatus status);

    @Query(value = "select s from UserSubscription s where s.userId = :userId order by s.createdAt desc, s.id desc",
            countQuery = "select count(s) from UserSubscription s where s.userId = :userId")
    Page<UserSubscription> findByUserIdOrderByCreatedAtDesc(@Param("userId") UUID userId, Pageable pageable);

    List<UserSubscription> findByStatusAndEndDateBefore(SubscriptionStatus status, LocalDate threshold);

    Page<UserSubscription> findByStatus(SubscriptionStatus status, Pageable pageable);
}
