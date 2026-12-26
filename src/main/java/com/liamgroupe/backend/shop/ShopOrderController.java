package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shop.dto.GuestOrderRequest;
import com.liamgroupe.backend.shop.dto.GuestOrderResponse;
import com.liamgroupe.backend.shop.dto.ShopOrderPublicResponse;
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
@RequestMapping("/api/shop/orders")
public class ShopOrderController {

    private final ShopOrderService orders;

    public ShopOrderController(ShopOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/{orderNo}")
    public ShopOrderPublicResponse findByOrderNo(@PathVariable String orderNo) {
        return orders.findByOrderNo(orderNo);
    }

    @PostMapping("/guest")
    public ResponseEntity<GuestOrderResponse> createGuestOrder(@Valid @RequestBody GuestOrderRequest request) {
        GuestOrderResponse response = orders.createGuestOrder(request);
        return ResponseEntity.created(URI.create("/api/shop/orders/" + response.orderNo())).body(response);
    }
}
