package com.liamgroupe.backend.shop.repository;

import com.liamgroupe.backend.shop.entity.ShopProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShopProductRepository extends JpaRepository<ShopProduct, Long> {

    List<ShopProduct> findByActiveTrue();
}
