package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import com.liamgroupe.backend.shared.util.WhatsAppLinkBuilder;
import com.liamgroupe.backend.shop.dto.GuestOrderRequest;
import com.liamgroupe.backend.shop.dto.GuestOrderResponse;
import com.liamgroupe.backend.shop.dto.ShopOrderPublicResponse;
import com.liamgroupe.backend.shop.dto.ShopOrderAdminResponse;
import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import com.liamgroupe.backend.shop.entity.ShopProduct;
import com.liamgroupe.backend.shop.repository.ShopOrderRepository;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Validator;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.liamgroupe.backend.shop.entity.ShopOrderStatus.CANCELLED;
import static com.liamgroupe.backend.shop.entity.ShopOrderStatus.COMPLETED;
import static com.liamgroupe.backend.shop.entity.ShopOrderStatus.CONFIRMED;
import static com.liamgroupe.backend.shop.entity.ShopOrderStatus.PENDING_WHATSAPP;
import static com.liamgroupe.backend.shop.entity.ShopOrderStatus.PREPARING;

@Service
public class ShopOrderService {

    private static final int MAX_ATTEMPTS = 5;
    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("9999999999.99");
    private static final Map<ShopOrderStatus, Set<ShopOrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING_WHATSAPP, Set.of(CONFIRMED, CANCELLED),
            CONFIRMED, Set.of(PREPARING, CANCELLED),
            PREPARING, Set.of(COMPLETED, CANCELLED));

    private final ShopOrderRepository orders;
    private final ShopProductRepository products;
    private final OrderNumberGenerator orderNumbers;
    private final Validator validator;
    private final TransactionTemplate transaction;
    private final String shopWhatsAppNumber;

    public ShopOrderService(ShopOrderRepository orders, ShopProductRepository products,
            OrderNumberGenerator orderNumbers, Validator validator, PlatformTransactionManager transactionManager,
            @Value("${liam.whatsapp.shop.number}") String shopWhatsAppNumber) {
        this.orders = orders;
        this.products = products;
        this.orderNumbers = orderNumbers;
        this.validator = validator;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.shopWhatsAppNumber = shopWhatsAppNumber;
    }

    @Transactional(readOnly = true)
    public ShopOrderPublicResponse findByOrderNo(String orderNo) {
        ShopOrder order = orders.findByOrderNoAndUserIdIsNull(orderNo)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
        var items = order.getItems().stream()
                .map(item -> new ShopOrderPublicResponse.Item(
                        item.getProductName(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        return new ShopOrderPublicResponse(order.getOrderNo(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt().toInstant(ZoneOffset.UTC), items);
    }

    public GuestOrderResponse createGuestOrder(GuestOrderRequest request) {
        if (request == null || !validator.validate(request).isEmpty()) {
            throw new ValidationException("Les données de la commande invitée sont invalides.");
        }

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                return transaction.execute(status -> saveGuestOrder(request));
            } catch (DataIntegrityViolationException error) {
                if (!isOrderNumberCollision(error)) {
                    throw error;
                }
            }
        }
        throw new ConflictException("Impossible d’attribuer un numéro de commande. Réessaie.");
    }

    @Transactional(readOnly = true)
    public Page<ShopOrderAdminResponse> listOrders(
            ShopOrderStatus status, LocalDate dateFrom, LocalDate dateTo, int page, int size) {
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
        Specification<ShopOrder> filters = (root, query, builder) -> {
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
        return orders.findAll(filters, pageable).map(ShopOrderService::toAdminResponse);
    }

    @Transactional(readOnly = true)
    public ShopOrderAdminResponse getOrder(Long orderId) {
        return orders.findById(orderId).map(ShopOrderService::toAdminResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
    }

    @Transactional
    public ShopOrderAdminResponse updateStatus(Long orderId, ShopOrderStatus newStatus) {
        ShopOrder order = orders.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Commande introuvable"));
        ShopOrderStatus currentStatus = order.getStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of()).contains(newStatus)) {
            throw new BusinessRuleException("Transition de " + currentStatus + " vers " + newStatus + " non autorisée.");
        }
        order.setStatus(newStatus);
        return toAdminResponse(order);
    }

    private static ShopOrderAdminResponse toAdminResponse(ShopOrder order) {
        var items = order.getItems().stream()
                .map(item -> new ShopOrderAdminResponse.Item(
                        item.getProductId(), item.getProductName(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        return new ShopOrderAdminResponse(order.getId(), order.getOrderNo(), order.getUserId(), order.getGuestName(),
                order.getGuestPhone(), order.getStatus(), order.getTotalAmount(),
                order.getCreatedAt().toInstant(ZoneOffset.UTC), items);
    }

    private GuestOrderResponse saveGuestOrder(GuestOrderRequest request) {
        List<Long> productIds = request.items().stream().map(GuestOrderRequest.Item::productId).distinct().toList();
        Map<Long, ShopProduct> catalog = products.findAllById(productIds).stream()
                .collect(Collectors.toMap(ShopProduct::getId, Function.identity()));
        List<OrderLine> lines = request.items().stream().map(item -> resolveLine(item, catalog)).toList();
        BigDecimal total = lines.stream().map(OrderLine::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(MAX_ORDER_TOTAL) > 0) {
            throw new BusinessRuleException("Le total dépasse le montant maximal d’une commande boutique.");
        }

        String orderNo = orderNumbers.generate("ORD");
        String link = buildWhatsAppLink(orderNo, request, lines, total);
        ShopOrder order = new ShopOrder(orderNo, null, request.guestName(), request.guestPhone(), total);
        for (OrderLine line : lines) {
            ShopProduct product = line.product();
            order.addItem(product.getId(), product.getName(), line.quantity(), product.getPrice());
        }
        orders.saveAndFlush(order);
        return new GuestOrderResponse(orderNo, link, total);
    }

    private static OrderLine resolveLine(GuestOrderRequest.Item item, Map<Long, ShopProduct> catalog) {
        ShopProduct product = catalog.get(item.productId());
        if (product == null) {
            throw new ResourceNotFoundException("Produit introuvable : " + item.productId());
        }
        if (!product.isActive()) {
            throw new BusinessRuleException("Le produit « " + product.getName() + " » n’est plus disponible.");
        }
        return new OrderLine(product, item.quantity());
    }

    private String buildWhatsAppLink(String orderNo, GuestOrderRequest request, List<OrderLine> lines, BigDecimal total) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        DecimalFormat amounts = new DecimalFormat("#,##0.##", symbols);
        StringBuilder message = new StringBuilder("Nouvelle pré-commande boutique\n")
                .append("N° : ").append(orderNo).append('\n')
                .append("Client : ").append(request.guestName()).append('\n')
                .append("Téléphone : ").append(request.guestPhone()).append("\n\nArticles :\n");
        for (OrderLine line : lines) {
            message.append("- ").append(line.product().getName()).append(" × ").append(line.quantity())
                    .append(" = ").append(formatAmount(amounts, line.subtotal())).append(" FCFA\n");
        }
        message.append("\nTotal : ").append(formatAmount(amounts, total)).append(" FCFA");

        String link;
        try {
            link = WhatsAppLinkBuilder.buildLink(shopWhatsAppNumber, message.toString());
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("liam.whatsapp.shop.number doit contenir un numéro international valide.", error);
        }
        if (!URI.create(link).getPath().matches("/[1-9][0-9]{7,14}")) {
            throw new IllegalStateException("liam.whatsapp.shop.number doit contenir un numéro international valide.");
        }
        return link;
    }

    private static String formatAmount(DecimalFormat amounts, BigDecimal amount) {
        amounts.setMinimumFractionDigits(amount.stripTrailingZeros().scale() > 0 ? 2 : 0);
        return amounts.format(amount);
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

    @Transactional
    public List<String> cancelExpiredGuestOrders(LocalDateTime nowUtc, long expirationHours) {
        LocalDateTime cutoff = nowUtc.minusHours(expirationHours);
        var candidates = orders.findByStatusAndCreatedAtBefore(ShopOrderStatus.PENDING_WHATSAPP, cutoff).stream()
                .filter(order -> order.getUserId() == null)
                .sorted(Comparator.comparing(ShopOrder::getId))
                .toList();

        List<String> cancelled = new ArrayList<>();
        for (ShopOrder order : candidates) {
            if (orders.cancelExpiredGuestOrder(order.getId(), cutoff, nowUtc) == 1) {
                cancelled.add(order.getOrderNo());
            }
        }
        return List.copyOf(cancelled);
    }

    private record OrderLine(ShopProduct product, int quantity) {
        BigDecimal subtotal() {
            return product.getPrice().multiply(BigDecimal.valueOf(quantity));
        }
    }
}
