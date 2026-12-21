package com.liamgroupe.backend.restaurant.repository;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RestaurantOrderRepository extends JpaRepository<RestaurantOrder, Long> {

    Optional<RestaurantOrder> findByOrderNo(String orderNo);

    List<RestaurantOrder> findByStatusAndCreatedAtBefore(RestaurantOrderStatus status, LocalDateTime threshold);

    Page<RestaurantOrder> findByStatus(RestaurantOrderStatus status, Pageable pageable);
}
