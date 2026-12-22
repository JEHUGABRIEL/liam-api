package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderRequest;
import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderResponse;
import com.liamgroupe.backend.restaurant.dto.RestaurantOrderPublicResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/restaurant/orders")
public class RestaurantOrderController {

    private final RestaurantOrderService orders;

    public RestaurantOrderController(RestaurantOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/{orderNo}")
    public RestaurantOrderPublicResponse findByOrderNo(@PathVariable String orderNo) {
        return orders.findByOrderNo(orderNo);
    }

    @PostMapping("/guest")
    public ResponseEntity<GuestRestaurantOrderResponse> createGuestOrder(
            @Valid @RequestBody GuestRestaurantOrderRequest request) {
        GuestRestaurantOrderResponse response = orders.createGuestOrder(request);
        return ResponseEntity.created(URI.create("/api/restaurant/orders/" + response.orderNo())).body(response);
    }
}
