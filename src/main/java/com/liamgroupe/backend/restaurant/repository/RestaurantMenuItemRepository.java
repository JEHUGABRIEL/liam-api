package com.liamgroupe.backend.restaurant.repository;

import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestaurantMenuItemRepository extends JpaRepository<RestaurantMenuItem, Long> {

    List<RestaurantMenuItem> findByAvailableTrue();
}
