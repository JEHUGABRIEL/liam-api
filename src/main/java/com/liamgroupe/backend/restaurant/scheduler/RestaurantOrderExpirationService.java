package com.liamgroupe.backend.restaurant.scheduler;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
class RestaurantOrderExpirationService {

    private final RestaurantOrderRepository orders;

    RestaurantOrderExpirationService(RestaurantOrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    public List<String> cancelExpiredGuestOrders(LocalDateTime nowUtc, long expirationHours) {
        LocalDateTime cutoff = nowUtc.minusHours(expirationHours);
        var candidates = orders.findByStatusAndCreatedAtBefore(RestaurantOrderStatus.PENDING_WHATSAPP, cutoff).stream()
                .filter(order -> order.getUserId() == null)
                .sorted(Comparator.comparing(RestaurantOrder::getId))
                .toList();

        List<String> cancelled = new ArrayList<>();
        for (RestaurantOrder order : candidates) {
            if (orders.cancelExpiredGuestOrder(order.getId(), cutoff, nowUtc) == 1) {
                cancelled.add(order.getOrderNo());
            }
        }
        return List.copyOf(cancelled);
    }
}
