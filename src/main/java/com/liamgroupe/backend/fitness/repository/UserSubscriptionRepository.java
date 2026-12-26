package com.liamgroupe.backend.fitness.repository;

import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long>,
        JpaSpecificationExecutor<UserSubscription> {

    /** Use with ACTIVE, the only status guaranteed unique per user. */
    Optional<UserSubscription> findByUserIdAndStatus(UUID userId, SubscriptionStatus status);

    @Query(value = "select s from UserSubscription s where s.userId = :userId order by s.createdAt desc, s.id desc",
            countQuery = "select count(s) from UserSubscription s where s.userId = :userId")
    Page<UserSubscription> findByUserIdOrderByCreatedAtDesc(@Param("userId") UUID userId, Pageable pageable);

    List<UserSubscription> findByStatusAndEndDateBefore(SubscriptionStatus status, LocalDate threshold);

    @Modifying
    @Query("""
            update UserSubscription s
               set s.status = com.liamgroupe.backend.fitness.entity.SubscriptionStatus.EXPIRED, s.updatedAt = :updatedAt
             where s.id = :id and s.status = com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE
               and s.endDate < :today
            """)
    int expireIfOverdue(@Param("id") Long id, @Param("today") LocalDate today,
            @Param("updatedAt") LocalDateTime updatedAt);

    Page<UserSubscription> findByStatus(SubscriptionStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from UserSubscription s where s.id = :id")
    Optional<UserSubscription> findByIdForUpdate(@Param("id") Long id);
}
