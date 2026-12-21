package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shop.dto.GuestOrderRequest;
import com.liamgroupe.backend.shop.dto.GuestOrderResponse;
import jakarta.validation.Validator;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ShopOrderService {

    private static final int MAX_ATTEMPTS = 5;

    private final ShopGuestOrderCreationService creation;
    private final Validator validator;

    public ShopOrderService(ShopGuestOrderCreationService creation, Validator validator) {
        this.creation = creation;
        this.validator = validator;
    }

    public GuestOrderResponse createGuestOrder(GuestOrderRequest request) {
        if (request == null || !validator.validate(request).isEmpty()) {
            throw new ValidationException("Les données de la commande invitée sont invalides.");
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
        throw new ConflictException("Impossible d’attribuer un numéro de commande. Réessaie.");
    }

    private static boolean isOrderNumberCollision(DataIntegrityViolationException error) {
        for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException constraint) {
                return "23505".equals(constraint.getSQLState())
                        && "idx_shop_order_order_no".equals(constraint.getConstraintName());
            }
        }
        return false;
    }
}
