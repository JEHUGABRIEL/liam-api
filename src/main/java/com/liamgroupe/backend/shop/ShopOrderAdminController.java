package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shop.dto.ShopOrderAdminResponse;
import com.liamgroupe.backend.shop.dto.UpdateOrderStatusRequest;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/shop/orders")
public class ShopOrderAdminController {

    private final ShopOrderService orders;

    public ShopOrderAdminController(ShopOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public Page<ShopOrderAdminResponse> listOrders(
            @RequestParam(required = false) ShopOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(pattern = "uuuu-MM-dd") LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "uuuu-MM-dd") LocalDate dateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.listOrders(status, dateFrom, dateTo, page, size);
    }

    @GetMapping("/{id}")
    public ShopOrderAdminResponse getOrder(@PathVariable Long id) {
        return orders.getOrder(id);
    }

    @PatchMapping("/{id}/status")
    public ShopOrderAdminResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateOrderStatusRequest request) {
        return orders.updateStatus(id, request.status());
    }
}
