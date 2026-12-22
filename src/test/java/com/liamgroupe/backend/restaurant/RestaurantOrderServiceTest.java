package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderRequest;
import com.liamgroupe.backend.restaurant.dto.GuestRestaurantOrderRequest.Item;
import com.liamgroupe.backend.restaurant.entity.MenuItemCategory;
import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RestaurantOrderServiceTest {

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final String ORDER_NO = "OGAB-20250115-0001";
    private static final String PHONE = "+236 75 00 00 00";

    private final RestaurantOrderRepository orders = mock(RestaurantOrderRepository.class);
    private final RestaurantMenuItemRepository menu = mock(RestaurantMenuItemRepository.class);
    private final OrderNumberGenerator numbers = mock(OrderNumberGenerator.class);
    private final RestaurantOrderService service = new RestaurantOrderService(
            new RestaurantGuestOrderCreationService(orders, menu, numbers, "+236 76 00 00 00"),
            VALIDATORS.getValidator(), orders);

    @BeforeEach
    void stubOrderNumber() {
        when(numbers.generate("OGAB")).thenReturn(ORDER_NO);
    }

    @AfterAll
    static void closeValidator() {
        VALIDATORS.close();
    }

    @ParameterizedTest(name = "{0} vers {1} autorisée = {2}")
    @MethodSource("statusTransitions")
    void appliesExactlyTheAllowedOrderStatusTransitions(
            RestaurantOrderStatus current, RestaurantOrderStatus target, boolean allowed) {
        var order = new RestaurantOrder(ORDER_NO, null, "Marie Kotto", PHONE, "T5", BigDecimal.ZERO);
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
                "CONFIRMED:CANCELLED", "PREPARING:READY", "PREPARING:CANCELLED", "READY:SERVED", "READY:CANCELLED");
        return Arrays.stream(RestaurantOrderStatus.values()).flatMap(current ->
                Arrays.stream(RestaurantOrderStatus.values()).map(target ->
                        Arguments.of(current, target, allowed.contains(current.name() + ":" + target.name()))));
    }

    @Test
    void calculatesMenuPricesAndIncludesTheTableInWhatsApp() {
        givenMenu();

        var response = service.createGuestOrder(request(" T5 "));

        var order = savedOrder();
        assertThat(order.getTableNumber()).isEqualTo("T5");
        assertThat(order.getUserId()).isNull();
        assertThat(order.getStatus()).isEqualTo(RestaurantOrderStatus.PENDING_WHATSAPP);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("18000.00");
        assertThat(order.getItems()).extracting(line -> line.getUnitPrice().toPlainString())
                .containsExactly("8000.00", "5000.00");
        assertThat(response.orderNo()).isEqualTo(ORDER_NO);
        assertThat(response.totalAmount()).isEqualByComparingTo("18000.00");
        var link = URI.create(response.whatsappUrl());
        assertThat(link.getPath()).isEqualTo("/23676000000");
        assertThat(link.getQuery()).contains("Nouvelle pré-commande restaurant OGAB", "N° : " + ORDER_NO,
                "Table : T5", "Poulet braisé × 1 = 8 000 FCFA", "Boisson locale × 2 = 10 000 FCFA", "Total : 18 000 FCFA");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "           ", "\u00A0\u202F"})
    void treatsAnOmittedOrBlankTableAsAbsent(String table) {
        givenMenu();

        var response = service.createGuestOrder(request(table));

        assertThat(savedOrder().getTableNumber()).isNull();
        assertThat(URI.create(response.whatsappUrl()).getQuery()).doesNotContain("Table :");
    }

    @ParameterizedTest
    @ValueSource(strings = {" Terrasse-3 ", "\u00A0Terrasse-3\u202F"})
    void validatesTheLengthOfTheTableNumberAfterTrimming(String table) {
        givenMenu();

        service.createGuestOrder(request(table));

        assertThat(savedOrder().getTableNumber()).isEqualTo("Terrasse-3");
    }

    @Test
    void rejectsAnUnknownMenuItem() {
        when(menu.findAllById(List.of(3L, 7L))).thenReturn(List.of());
        assertThatThrownBy(() -> service.createGuestOrder(request(null))).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsAnUnavailableMenuItemWithItsName() {
        var unavailable = item(3, "Poulet braisé", "8000.00");
        unavailable.setAvailable(false);
        when(menu.findAllById(List.of(3L, 7L))).thenReturn(List.of(unavailable));
        assertThatThrownBy(() -> service.createGuestOrder(request(null))).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Poulet braisé");
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsInvalidQuantities(int quantity) {
        var request = new GuestRestaurantOrderRequest(List.of(new Item(3L, quantity)), "Marie Kotto", PHONE, null);
        assertThatThrownBy(() -> service.createGuestOrder(request)).isInstanceOf(ValidationException.class);
        verifyNoInteractions(orders, menu);
    }

    @ParameterizedTest
    @ValueSource(strings = {"incorrect", "--------", "+236 75"})
    void rejectsInvalidGuestPhones(String phone) {
        var request = new GuestRestaurantOrderRequest(List.of(new Item(3L, 1)), "Marie Kotto", phone, null);
        assertThatThrownBy(() -> service.createGuestOrder(request)).isInstanceOf(ValidationException.class);
        verifyNoInteractions(orders, menu);
    }

    @Test
    void rejectsATableNumberOverTenCharacters() {
        assertThatThrownBy(() -> service.createGuestOrder(request("Terrasse-33"))).isInstanceOf(ValidationException.class);
        verifyNoInteractions(orders, menu);
    }

    private void givenMenu() {
        when(menu.findAllById(List.of(3L, 7L))).thenReturn(List.of(
                item(3, "Poulet braisé", "8000.00"), item(7, "Boisson locale", "5000.00")));
    }

    private RestaurantOrder savedOrder() {
        var argument = ArgumentCaptor.forClass(RestaurantOrder.class);
        verify(orders).saveAndFlush(argument.capture());
        return argument.getValue();
    }

    private static GuestRestaurantOrderRequest request(String table) {
        return new GuestRestaurantOrderRequest(List.of(new Item(3L, 1), new Item(7L, 2)), "Marie Kotto", PHONE, table);
    }

    private static RestaurantMenuItem item(long id, String name, String price) {
        var item = new RestaurantMenuItem(name, null, MenuItemCategory.AUTRE, new BigDecimal(price), null);
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
