package com.liamgroupe.backend.fitness.repository;

import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {

    List<SubscriptionPlan> findByActiveTrue();

    Optional<SubscriptionPlan> findByIdAndActiveTrue(Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from SubscriptionPlan p where p.id = :id and p.active = true")
    Optional<SubscriptionPlan> findActiveForSubscription(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SubscriptionPlan p where p.id = :id")
    Optional<SubscriptionPlan> findByIdForUpdate(@Param("id") Long id);
}
