package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.RestaurantOrderAdminResponse;
import com.liamgroupe.backend.restaurant.dto.UpdateRestaurantOrderStatusRequest;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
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
@RequestMapping("/api/admin/restaurant/orders")
public class RestaurantOrderAdminController {

    private final RestaurantOrderService orders;

    public RestaurantOrderAdminController(RestaurantOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public Page<RestaurantOrderAdminResponse> listOrders(
            @RequestParam(required = false) RestaurantOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(pattern = "uuuu-MM-dd") LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(pattern = "uuuu-MM-dd") LocalDate dateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.listOrders(status, dateFrom, dateTo, page, size);
    }

    @GetMapping("/{id}")
    public RestaurantOrderAdminResponse getOrder(@PathVariable Long id) {
        return orders.getOrder(id);
    }

    @PatchMapping("/{id}/status")
    public RestaurantOrderAdminResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateRestaurantOrderStatusRequest request) {
        return orders.updateStatus(id, request.status());
    }
}
