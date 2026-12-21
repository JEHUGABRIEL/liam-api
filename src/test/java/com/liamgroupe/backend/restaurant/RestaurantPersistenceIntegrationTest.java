package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.entity.MenuItemCategory;
import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderItem;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PENDING_WHATSAPP;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@Transactional
class RestaurantPersistenceIntegrationTest {

    @Autowired
    private RestaurantMenuItemRepository menu;
    @Autowired
    private RestaurantOrderRepository orders;
    @Autowired
    private EntityManager entityManager;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @Test
    void persistsTheOrderAndItsMenuSnapshotAndRemovesAnOrphanedLine() {
        var drink = menu.saveAndFlush(new RestaurantMenuItem("Bissap", null, MenuItemCategory.BOISSON,
                new BigDecimal("1250.50"), null));
        var unavailable = new RestaurantMenuItem("Autre boisson", null, MenuItemCategory.BOISSON, BigDecimal.ZERO, null);
        unavailable.setAvailable(false);
        menu.saveAndFlush(unavailable);
        assertThat(menu.findByAvailableTrue()).extracting(RestaurantMenuItem::getId)
                .contains(drink.getId()).doesNotContain(unavailable.getId());

        String orderNo = "RES-" + UUID.randomUUID().toString().substring(0, 24);
        var order = new RestaurantOrder(orderNo, null, "Jean Dupont", "+236 72 00 00 00", "Terrasse-3",
                new BigDecimal("2501.00"));
        order.addItem(drink.getId(), drink.getName(), 2, drink.getPrice());
        orders.saveAndFlush(order);
        entityManager.clear();

        var saved = orders.findByOrderNo(orderNo).orElseThrow();
        assertThat(saved.getTableNumber()).isEqualTo("Terrasse-3");
        assertThat(saved.getStatus()).isEqualTo(PENDING_WHATSAPP);
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("2501.00");
        assertThat(orders.findByStatusAndCreatedAtBefore(PENDING_WHATSAPP, LocalDateTime.now(ZoneOffset.UTC).plusHours(1)))
                .extracting(RestaurantOrder::getOrderNo).contains(orderNo);
        assertThat(saved.getItems()).hasSize(1);
        var line = saved.getItems().getFirst();
        assertThat(line.getMenuItemId()).isEqualTo(drink.getId());
        assertThat(line.getItemName()).isEqualTo("Bissap");
        assertThat(line.getQuantity()).isEqualTo(2);
        assertThat(line.getUnitPrice()).isEqualByComparingTo("1250.50");

        saved.setStatus(READY);
        saved.removeItem(line);
        orders.flush();
        entityManager.clear();

        assertThat(orders.findByStatus(READY, PageRequest.of(0, 20))).extracting(RestaurantOrder::getOrderNo)
                .contains(orderNo);
        assertThat(entityManager.find(RestaurantOrderItem.class, line.getId())).isNull();
    }
}
