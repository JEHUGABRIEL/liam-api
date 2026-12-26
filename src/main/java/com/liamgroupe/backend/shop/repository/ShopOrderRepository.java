package com.liamgroupe.backend.shop.repository;

import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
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

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long>, JpaSpecificationExecutor<ShopOrder> {

    Optional<ShopOrder> findByOrderNo(String orderNo);

    Optional<ShopOrder> findByOrderNoAndUserIdIsNull(String orderNo);

    List<ShopOrder> findByStatusAndCreatedAtBefore(ShopOrderStatus status, LocalDateTime threshold);

    @Modifying
    @Query("""
            update ShopOrder o
               set o.status = com.liamgroupe.backend.shop.entity.ShopOrderStatus.CANCELLED, o.updatedAt = :now
             where o.id = :id and o.userId is null
               and o.status = com.liamgroupe.backend.shop.entity.ShopOrderStatus.PENDING_WHATSAPP
               and o.createdAt < :cutoff
            """)
    int cancelExpiredGuestOrder(@Param("id") Long id, @Param("cutoff") LocalDateTime cutoff,
            @Param("now") LocalDateTime nowUtc);

    Page<ShopOrder> findByStatus(ShopOrderStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ShopOrder o where o.id = :id")
    Optional<ShopOrder> findByIdForUpdate(@Param("id") Long id);
}
