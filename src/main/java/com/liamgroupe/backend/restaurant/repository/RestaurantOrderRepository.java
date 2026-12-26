package com.liamgroupe.backend.restaurant.repository;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RestaurantOrderRepository extends JpaRepository<RestaurantOrder, Long>, JpaSpecificationExecutor<RestaurantOrder> {

    Optional<RestaurantOrder> findByOrderNo(String orderNo);

    Optional<RestaurantOrder> findByOrderNoAndUserIdIsNull(String orderNo);

    List<RestaurantOrder> findByStatusAndCreatedAtBefore(RestaurantOrderStatus status, LocalDateTime threshold);

    Page<RestaurantOrder> findByStatus(RestaurantOrderStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RestaurantOrder o where o.id = :id")
    Optional<RestaurantOrder> findByIdForUpdate(@Param("id") Long id);
}
