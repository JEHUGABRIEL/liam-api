package com.liamgroupe.backend.shop;

import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import com.liamgroupe.backend.shop.dto.GuestOrderRequest;
import com.liamgroupe.backend.shop.dto.GuestOrderRequest.Item;
import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopOrderStatus;
import com.liamgroupe.backend.shop.entity.ShopProduct;
import com.liamgroupe.backend.shop.repository.ShopOrderRepository;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.net.URI;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShopOrderServiceTest {

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final String NUMBER = "ORD-20250115-0001";
    private static final String PHONE = "+236 72 00 00 00";

    private final ShopOrderRepository orders = mock(ShopOrderRepository.class);
    private final ShopProductRepository products = mock(ShopProductRepository.class);
    private final OrderNumberGenerator numbers = mock(OrderNumberGenerator.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final ShopOrderService service = service("+236 70 00 00 00");

    @BeforeEach
    void prepareTransactions() {
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(numbers.generate("ORD")).thenReturn(NUMBER);
    }

    @AfterAll
    static void closeValidator() {
        VALIDATORS.close();
    }

    @ParameterizedTest(name = "{0} vers {1} autorisée = {2}")
    @MethodSource("statusTransitions")
    void appliesExactlyTheAllowedOrderStatusTransitions(
            ShopOrderStatus current, ShopOrderStatus target, boolean allowed) {
        var order = new ShopOrder(NUMBER, null, "Jean Dupont", PHONE, BigDecimal.ZERO);
        order.setStatus(current);
        ReflectionTestUtils.setField(order, "createdAt", LocalDateTime.of(2025, 1, 15, 10, 30));
        when(orders.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        if (allowed) {
            assertThat(service.updateStatus(1L, target).status()).isEqualTo(target);
            assertThat(order.getStatus()).isEqualTo(target);
        } else {
            assertThatThrownBy(() -> service.updateStatus(1L, target))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Transition de " + current + " vers " + target);
            assertThat(order.getStatus()).isEqualTo(current);
        }
    }

    private static Stream<Arguments> statusTransitions() {
        var allowed = Set.of("PENDING_WHATSAPP:CONFIRMED", "PENDING_WHATSAPP:CANCELLED", "CONFIRMED:PREPARING",
                "CONFIRMED:CANCELLED", "PREPARING:COMPLETED", "PREPARING:CANCELLED");
        return Arrays.stream(ShopOrderStatus.values()).flatMap(current ->
                Arrays.stream(ShopOrderStatus.values()).map(target ->
                        Arguments.of(current, target, allowed.contains(current.name() + ":" + target.name()))));
    }

    @Test
    void createsAGuestOrderWithCatalogPricesAndAWhatsAppLink() {
        when(products.findAllById(List.of(1L, 5L))).thenReturn(
                List.of(product(1, "Produit A", "25000.00", true), product(5, "Produit B", "15000.00", true)));

        var result = service.createGuestOrder(guestRequest(new Item(1L, 2), new Item(5L, 1)));

        var savedOrder = ArgumentCaptor.forClass(ShopOrder.class);
        verify(orders).saveAndFlush(savedOrder.capture());
        var order = savedOrder.getValue();
        assertThat(order.getOrderNo()).isEqualTo(NUMBER);
        assertThat(order.getUserId()).isNull();
        assertThat(order.getWhatsappSentAt()).isNull();
        assertThat(order.getStatus()).isEqualTo(ShopOrderStatus.PENDING_WHATSAPP);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("65000.00");
        assertThat(order.getItems()).extracting(item -> item.getUnitPrice().toPlainString())
                .containsExactly("25000.00", "15000.00");
        assertThat(result.totalAmount()).isEqualByComparingTo("65000.00");
        assertThat(result.orderNo()).isEqualTo(NUMBER);
        URI link = URI.create(result.whatsappUrl());
        assertThat(link.getHost()).isEqualTo("wa.me");
        assertThat(link.getPath()).isEqualTo("/23670000000");
        assertThat(link.getQuery()).contains("N° : " + NUMBER, "Téléphone : " + PHONE, "- Produit A × 2 = 50 000 FCFA",
                "- Produit B × 1 = 15 000 FCFA", "Total : 65 000 FCFA");
    }

    @Test
    void keepsDuplicateProductsAsSeparateLinesAndDisplaysFractionalPrices() {
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product(1, "Produit A", "1250.50", true)));

        var result = service.createGuestOrder(guestRequest(new Item(1L, 1), new Item(1L, 2)));

        var savedOrder = ArgumentCaptor.forClass(ShopOrder.class);
        verify(orders).saveAndFlush(savedOrder.capture());
        assertThat(savedOrder.getValue().getItems()).extracting(item -> item.getQuantity()).containsExactly(1, 2);
        assertThat(URI.create(result.whatsappUrl()).getQuery())
                .contains("1 250,50 FCFA", "2 501 FCFA", "Total : 3 751,50 FCFA");
    }

    @Test
    void rejectsMissingProductsAndInactiveProducts() {
        when(products.findAllById(List.of(5L))).thenReturn(List.of());
        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(5L, 1))))
                .isInstanceOf(ResourceNotFoundException.class);

        when(products.findAllById(List.of(5L))).thenReturn(List.of(product(5, "Produit B", "100.00", false)));
        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(5L, 1))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Produit B");
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsInvalidQuantities(int quantity) {
        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(1L, quantity))))
                .isInstanceOf(ValidationException.class);
        verifyNoInteractions(products, orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "+---- ----", "1234-567", "+12345678901234567890"})
    void rejectsInvalidPhoneNumbers(String phone) {
        var request = new GuestOrderRequest(List.of(new Item(1L, 1)), "Jean Dupont", phone);
        assertThatThrownBy(() -> service.createGuestOrder(request)).isInstanceOf(ValidationException.class);
        verifyNoInteractions(products, orders);
    }

    @Test
    void rejectsAnUnrepresentableTotalBeforeSaving() {
        when(products.findAllById(List.of(1L)))
                .thenReturn(List.of(product(1, "Produit A", "9999999999.99", true)));
        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(1L, 2))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("montant maximal");
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "invalide", "+12"})
    void refusesToPersistWhenTheShopNumberIsMisconfigured(String shopPhone) {
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product(1, "Produit A", "2.00", true)));
        assertThatThrownBy(() -> service(shopPhone).createGuestOrder(guestRequest(new Item(1L, 1))))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(orders);
    }

    @Test
    void retriesOnlyAnOrderNumberCollisionInASeparateTransaction() {
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product(1, "Produit A", "2.00", true)));
        when(numbers.generate("ORD")).thenReturn(NUMBER, "ORD-20250115-0002");
        when(orders.saveAndFlush(any(ShopOrder.class))).thenThrow(integrity("23505", "idx_shop_order_order_no"))
                .thenAnswer(call -> call.getArgument(0));

        assertThat(service.createGuestOrder(guestRequest(new Item(1L, 1))).orderNo()).isEqualTo("ORD-20250115-0002");
        verify(transactions, times(2)).getTransaction(any());
        verify(transactions).rollback(any());
        verify(transactions).commit(any());
    }

    @Test
    void stopsAfterFiveCollisions() {
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product(1, "Produit A", "2.00", true)));
        when(orders.saveAndFlush(any(ShopOrder.class))).thenThrow(integrity("23505", "idx_shop_order_order_no"));

        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(1L, 1))))
                .isInstanceOf(ConflictException.class);
        verify(transactions, times(5)).rollback(any());
    }

    @Test
    void doesNotRetryAnUnrelatedIntegrityError() {
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product(1, "Produit A", "2.00", true)));
        var check = integrity("23514", "chk_shop_order_item_quantity");
        when(orders.saveAndFlush(any(ShopOrder.class))).thenThrow(check);

        assertThatThrownBy(() -> service.createGuestOrder(guestRequest(new Item(1L, 1)))).isSameAs(check);
        verify(orders).saveAndFlush(any(ShopOrder.class));
    }

    private ShopOrderService service(String whatsappNumber) {
        return new ShopOrderService(orders, products, numbers, VALIDATORS.getValidator(), transactions, whatsappNumber);
    }

    private static GuestOrderRequest guestRequest(Item... items) {
        return new GuestOrderRequest(List.of(items), "Jean Dupont", PHONE);
    }

    private static ShopProduct product(long id, String name, String price, boolean active) {
        var product = new ShopProduct(name, null, new BigDecimal(price), null);
        product.setActive(active);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private static DataIntegrityViolationException integrity(String state, String constraint) {
        return new DataIntegrityViolationException("Échec de l’insertion",
                new ConstraintViolationException("Contrainte", new SQLException("Contrainte", state), constraint));
    }
}
