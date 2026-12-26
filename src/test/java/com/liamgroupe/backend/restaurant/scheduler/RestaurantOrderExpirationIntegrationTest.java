package com.liamgroupe.backend.restaurant.scheduler;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CANCELLED;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CONFIRMED;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PENDING_WHATSAPP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key",
        "liam.restaurant.guest-order.expiration-hours=24"
})
class RestaurantOrderExpirationIntegrationTest {

    private final List<Long> createdIds = new ArrayList<>();

    @Autowired
    private RestaurantOrderExpirationScheduler scheduler;
    @Autowired
    private RestaurantOrderExpirationService service;
    @Autowired
    private RestaurantOrderRepository orders;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactions;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @AfterEach
    void cleanUp() {
        orders.deleteAllById(createdIds);
    }

    @Test
    void cancelsOnlyExpiredPendingGuestOrdersAndCanRunTwice() {
        var now = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        var expired = createOrder(PENDING_WHATSAPP, now.minusHours(25), null);
        var recent = createOrder(PENDING_WHATSAPP, now.minusHours(23), null);
        var confirmed = createOrder(CONFIRMED, now.minusHours(48), null);
        var cancelled = createOrder(CANCELLED, now.minusHours(48), null);
        var registered = createOrder(PENDING_WHATSAPP, now.minusHours(48), UUID.randomUUID());

        scheduler.expireGuestOrders();

        var firstRun = reload(expired);
        assertThat(firstRun.getStatus()).isEqualTo(CANCELLED);
        assertThat(firstRun.getUpdatedAt()).isAfter(now.minusHours(25));
        assertThat(reload(recent).getStatus()).isEqualTo(PENDING_WHATSAPP);
        assertThat(reload(confirmed).getStatus()).isEqualTo(CONFIRMED);
        assertThat(reload(cancelled).getStatus()).isEqualTo(CANCELLED);
        assertThat(reload(registered).getStatus()).isEqualTo(PENDING_WHATSAPP);

        scheduler.expireGuestOrders();

        assertThat(reload(expired).getUpdatedAt()).isEqualTo(firstRun.getUpdatedAt());
        assertThat(reload(cancelled).getUpdatedAt()).isEqualTo(now.minusHours(48));
    }

    @Test
    void appliesTheGivenDurationAndKeepsAnOrderExactlyAtTheCutoff() {
        var now = LocalDateTime.of(2025, 1, 15, 1, 0);
        var expired = createOrder(PENDING_WHATSAPP, now.minusHours(12).minusSeconds(1), null);
        var cutoff = createOrder(PENDING_WHATSAPP, now.minusHours(12), null);

        assertThat(service.cancelExpiredGuestOrders(now, 12)).containsExactly(expired.getOrderNo());
        assertThat(reload(expired).getUpdatedAt()).isEqualTo(now);
        assertThat(reload(cutoff).getStatus()).isEqualTo(PENDING_WHATSAPP);
    }

    @Test
    void doesNotOverwriteAConfirmationWhenRecheckingAnExpiredCandidate() {
        var now = LocalDateTime.of(2025, 1, 15, 1, 0);
        var candidate = createOrder(PENDING_WHATSAPP, now.minusHours(25), null);
        jdbc.update("UPDATE restaurant_order SET status = 'CONFIRMED' WHERE id = ?", candidate.getId());

        var changed = new TransactionTemplate(transactions).execute(status ->
                orders.cancelExpiredGuestOrder(candidate.getId(), now.minusHours(24), now));

        assertThat(changed).isZero();
        assertThat(reload(candidate).getStatus()).isEqualTo(CONFIRMED);
    }

    @Test
    void rollsBackEveryCancellationWhenTheTransactionFails() {
        var now = LocalDateTime.of(2025, 1, 15, 1, 0);
        var first = createOrder(PENDING_WHATSAPP, now.minusHours(25), null);
        var second = createOrder(PENDING_WHATSAPP, now.minusHours(26), null);
        var failure = new IllegalStateException("Échec de recette");

        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertThat(service.cancelExpiredGuestOrders(now, 24)).containsExactly(first.getOrderNo(), second.getOrderNo());
            throw failure;
        })).isSameAs(failure);

        assertThat(reload(first).getStatus()).isEqualTo(PENDING_WHATSAPP);
        assertThat(reload(second).getStatus()).isEqualTo(PENDING_WHATSAPP);
    }

    private RestaurantOrder createOrder(RestaurantOrderStatus status, LocalDateTime createdAt, UUID userId) {
        var order = new RestaurantOrder("TEST-" + UUID.randomUUID().toString().substring(0, 24), userId,
                userId == null ? "Jean Dupont" : null, userId == null ? "+236 72 00 00 00" : null, null, BigDecimal.ZERO);
        order.setStatus(status);
        orders.saveAndFlush(order);
        createdIds.add(order.getId());
        jdbc.update("UPDATE restaurant_order SET created_at = ?, updated_at = ? WHERE id = ?", createdAt, createdAt, order.getId());
        return order;
    }

    private RestaurantOrder reload(RestaurantOrder order) {
        return orders.findById(order.getId()).orElseThrow();
    }
}
