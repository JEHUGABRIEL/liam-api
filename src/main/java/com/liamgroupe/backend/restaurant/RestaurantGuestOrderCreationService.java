package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderRequest;
import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderResponse;
import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import com.liamgroupe.backend.shared.util.WhatsAppLinkBuilder;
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
class RestaurantGuestOrderCreationService {

    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("9999999999.99");

    private final RestaurantOrderRepository orders;
    private final RestaurantMenuItemRepository menu;
    private final OrderNumberGenerator orderNumbers;
    private final String restaurantWhatsAppNumber;

    RestaurantGuestOrderCreationService(RestaurantOrderRepository orders, RestaurantMenuItemRepository menu,
            OrderNumberGenerator orderNumbers, @Value("${liam.whatsapp.restaurant.number}") String restaurantWhatsAppNumber) {
        this.orders = orders;
        this.menu = menu;
        this.orderNumbers = orderNumbers;
        this.restaurantWhatsAppNumber = restaurantWhatsAppNumber;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GuestRestaurantOrderResponse create(GuestRestaurantOrderRequest request) {
        List<Long> ids = request.items().stream().map(GuestRestaurantOrderRequest.Item::menuItemId).distinct().toList();
        Map<Long, RestaurantMenuItem> catalog = menu.findAllById(ids).stream()
                .collect(Collectors.toMap(RestaurantMenuItem::getId, Function.identity()));
        List<OrderLine> lines = request.items().stream().map(item -> resolveLine(item, catalog)).toList();
        BigDecimal total = lines.stream().map(OrderLine::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(MAX_ORDER_TOTAL) > 0) {
            throw new BusinessRuleException("Le total dépasse le montant maximal d’une commande OGAB.");
        }

        String orderNo = orderNumbers.generate("OGAB");
        String whatsappUrl = buildWhatsAppLink(orderNo, request, lines, total);
        var order = new RestaurantOrder(orderNo, null, request.guestName(), request.guestPhone(), request.tableNumber(), total);
        for (OrderLine line : lines) {
            var item = line.menuItem();
            order.addItem(item.getId(), item.getName(), line.quantity(), item.getPrice());
        }
        orders.saveAndFlush(order);
        return new GuestRestaurantOrderResponse(orderNo, whatsappUrl, total);
    }

    private static OrderLine resolveLine(GuestRestaurantOrderRequest.Item item, Map<Long, RestaurantMenuItem> catalog) {
        RestaurantMenuItem menuItem = catalog.get(item.menuItemId());
        if (menuItem == null) {
            throw new ResourceNotFoundException("Article du menu introuvable : " + item.menuItemId());
        }
        if (!menuItem.isAvailable()) {
            throw new BusinessRuleException("L’article « " + menuItem.getName() + " » n’est plus disponible.");
        }
        return new OrderLine(menuItem, item.quantity());
    }

    private String buildWhatsAppLink(String orderNo, GuestRestaurantOrderRequest request, List<OrderLine> lines,
            BigDecimal total) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        var amounts = new DecimalFormat("#,##0.##", symbols);
        var message = new StringBuilder("Nouvelle pré-commande restaurant OGAB\n")
                .append("N° : ").append(orderNo).append('\n')
                .append("Client : ").append(request.guestName()).append('\n')
                .append("Téléphone : ").append(request.guestPhone()).append('\n');
        if (request.tableNumber() != null) {
            message.append("Table : ").append(request.tableNumber()).append('\n');
        }
        message.append("\nArticles :\n");
        for (OrderLine line : lines) {
            message.append("- ").append(line.menuItem().getName()).append(" × ").append(line.quantity())
                    .append(" = ").append(formatAmount(amounts, line.subtotal())).append(" FCFA\n");
        }
        message.append("\nTotal : ").append(formatAmount(amounts, total)).append(" FCFA");

        String link;
        try {
            link = WhatsAppLinkBuilder.buildLink(restaurantWhatsAppNumber, message.toString());
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("liam.whatsapp.restaurant.number doit contenir un numéro international valide.", error);
        }
        if (!URI.create(link).getPath().matches("/[1-9][0-9]{7,14}")) {
            throw new IllegalStateException("liam.whatsapp.restaurant.number doit contenir un numéro international valide.");
        }
        return link;
    }

    private static String formatAmount(DecimalFormat format, BigDecimal amount) {
        format.setMinimumFractionDigits(amount.stripTrailingZeros().scale() > 0 ? 2 : 0);
        return format.format(amount);
    }

    private record OrderLine(RestaurantMenuItem menuItem, int quantity) {
        BigDecimal subtotal() {
            return menuItem.getPrice().multiply(BigDecimal.valueOf(quantity));
        }
    }
}
