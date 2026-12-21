package com.liamgroupe.backend.shop.repository;

import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long> {

    Optional<ShopOrder> findByOrderNo(String orderNo);

    Optional<ShopOrder> findByOrderNoAndUserIdIsNull(String orderNo);

    List<ShopOrder> findByStatusAndCreatedAtBefore(ShopOrderStatus status, LocalDateTime threshold);

    Page<ShopOrder> findByStatus(ShopOrderStatus status, Pageable pageable);
}
