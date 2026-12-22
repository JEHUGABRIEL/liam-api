package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderRequest;
import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderResponse;
import com.liamgroupe.backend.restaurant.dto.RestaurantOrderAdminResponse;
import com.liamgroupe.backend.restaurant.dto.RestaurantOrderPublicResponse;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Validator;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CANCELLED;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CONFIRMED;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PENDING_WHATSAPP;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PREPARING;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.READY;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.SERVED;

@Service
public class RestaurantOrderService {

    private static final int MAX_ATTEMPTS = 5;
    private static final Map<RestaurantOrderStatus, Set<RestaurantOrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING_WHATSAPP, Set.of(CONFIRMED, CANCELLED),
            CONFIRMED, Set.of(PREPARING, CANCELLED),
            PREPARING, Set.of(READY, CANCELLED),
            READY, Set.of(SERVED, CANCELLED));

    private final RestaurantGuestOrderCreationService creation;
    private final Validator validator;
    private final RestaurantOrderRepository orders;

    public RestaurantOrderService(RestaurantGuestOrderCreationService creation, Validator validator,
            RestaurantOrderRepository orders) {
        this.creation = creation;
        this.validator = validator;
        this.orders = orders;
    }

    public GuestRestaurantOrderResponse createGuestOrder(GuestRestaurantOrderRequest request) {
        if (request == null || !validator.validate(request).isEmpty()) {
            throw new ValidationException("Les données de la commande invitée OGAB sont invalides.");
        }

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                return creation.create(request);
            } catch (DataIntegrityViolationException error) {
                if (!isOrderNumberCollision(error)) {
                    throw error;
                }
            }
        }
        throw new ConflictException("Impossible d’attribuer un numéro de commande OGAB. Réessaie.");
    }

    @Transactional(readOnly = true)
    public RestaurantOrderPublicResponse findByOrderNo(String orderNo) {
        RestaurantOrder order = orders.findByOrderNoAndUserIdIsNull(orderNo)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
        var items = order.getItems().stream()
                .map(item -> new RestaurantOrderPublicResponse.Item(
                        item.getItemName(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        return new RestaurantOrderPublicResponse(order.getOrderNo(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt().toInstant(ZoneOffset.UTC), items);
    }

    @Transactional(readOnly = true)
    public Page<RestaurantOrderAdminResponse> listOrders(
            RestaurantOrderStatus status, LocalDate dateFrom, LocalDate dateTo, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ValidationException("La page doit être valide et la taille comprise entre 1 et 100.");
        }
        if ((dateFrom != null && (dateFrom.getYear() < 1 || dateFrom.getYear() > 9999))
                || (dateTo != null && (dateTo.getYear() < 1 || dateTo.getYear() > 9999))) {
            throw new ValidationException("Les dates doivent être comprises entre les années 0001 et 9999.");
        }
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new ValidationException("dateFrom doit précéder ou être égale à dateTo.");
        }

        LocalDateTime from = dateFrom == null ? null : dateFrom.atStartOfDay();
        LocalDateTime toExclusive = dateTo == null ? null : dateTo.plusDays(1).atStartOfDay();
        Specification<RestaurantOrder> filters = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (toExclusive != null) {
                predicates.add(builder.lessThan(root.get("createdAt"), toExclusive));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return orders.findAll(filters, pageable).map(RestaurantOrderService::toAdminResponse);
    }

    @Transactional(readOnly = true)
    public RestaurantOrderAdminResponse getOrder(Long orderId) {
        return orders.findById(orderId).map(RestaurantOrderService::toAdminResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
    }

    @Transactional
    public RestaurantOrderAdminResponse updateStatus(Long orderId, RestaurantOrderStatus newStatus) {
        RestaurantOrder order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
        RestaurantOrderStatus currentStatus = order.getStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of()).contains(newStatus)) {
            throw new BusinessRuleException("Transition de " + currentStatus + " vers " + newStatus + " non autorisée.");
        }
        order.setStatus(newStatus);
        return toAdminResponse(order);
    }

    private static RestaurantOrderAdminResponse toAdminResponse(RestaurantOrder order) {
        var items = order.getItems().stream()
                .map(item -> new RestaurantOrderAdminResponse.Item(
                        item.getMenuItemId(), item.getItemName(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        return new RestaurantOrderAdminResponse(order.getId(), order.getOrderNo(), order.getUserId(), order.getGuestName(),
                order.getGuestPhone(), order.getTableNumber(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt().toInstant(ZoneOffset.UTC), items);
    }

    private static boolean isOrderNumberCollision(DataIntegrityViolationException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint) {
                return "23505".equals(constraint.getSQLState())
                        && "idx_restaurant_order_order_no".equals(constraint.getConstraintName());
            }
        }
        return false;
    }
}
