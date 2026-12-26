package com.liamgroupe.backend.restaurant.repository;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RestaurantOrderRepository extends JpaRepository<RestaurantOrder, Long>, JpaSpecificationExecutor<RestaurantOrder> {

    Optional<RestaurantOrder> findByOrderNo(String orderNo);

    Optional<RestaurantOrder> findByOrderNoAndUserIdIsNull(String orderNo);

    List<RestaurantOrder> findByStatusAndCreatedAtBefore(RestaurantOrderStatus status, LocalDateTime threshold);

    @Modifying
    @Query("""
            update RestaurantOrder o
               set o.status = com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CANCELLED, o.updatedAt = :now
             where o.id = :id and o.userId is null
               and o.status = com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PENDING_WHATSAPP
               and o.createdAt < :cutoff
            """)
    int cancelExpiredGuestOrder(@Param("id") Long id, @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime nowUtc);

    Page<RestaurantOrder> findByStatus(RestaurantOrderStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RestaurantOrder o where o.id = :id")
    Optional<RestaurantOrder> findByIdForUpdate(@Param("id") Long id);
}
