package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import com.liamgroupe.backend.shared.util.WhatsAppLinkBuilder;
import com.liamgroupe.backend.shop.dto.GuestOrderRequest;
import com.liamgroupe.backend.shop.dto.GuestOrderResponse;
import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopProduct;
import com.liamgroupe.backend.shop.repository.ShopOrderRepository;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
class ShopGuestOrderCreationService {

    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("9999999999.99");

    private final ShopOrderRepository orders;
    private final ShopProductRepository products;
    private final OrderNumberGenerator orderNumbers;
    private final String shopWhatsAppNumber;

    ShopGuestOrderCreationService(ShopOrderRepository orders, ShopProductRepository products,
            OrderNumberGenerator orderNumbers,
            @Value("${liam.whatsapp.shop.number}") String shopWhatsAppNumber) {
        this.orders = orders;
        this.products = products;
        this.orderNumbers = orderNumbers;
        this.shopWhatsAppNumber = shopWhatsAppNumber;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GuestOrderResponse create(GuestOrderRequest request) {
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

    private record OrderLine(ShopProduct product, int quantity) {
        BigDecimal subtotal() {
            return product.getPrice().multiply(BigDecimal.valueOf(quantity));
        }
    }
}
