package com.liamgroupe.backend.restaurant;

import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.CONFIRMED;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PENDING_WHATSAPP;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.PREPARING;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.READY;
import static com.liamgroupe.backend.restaurant.entity.RestaurantOrderStatus.SERVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key",
        "liam.whatsapp.restaurant.number=+236 76 00 00 00"
})
@AutoConfigureMockMvc
class RestaurantOrderAdminIntegrationTest {

    private static final String ENDPOINT = "/api/admin/restaurant/orders";
    private static final String PHONE = "+236 72 00 00 00";
    private static final LocalDateTime TEST_TIME = LocalDateTime.parse("2025-01-15T10:30:00");

    private final List<Long> createdOrders = new ArrayList<>();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RestaurantOrderRepository orders;
    @MockBean
    private JwtDecoder decoder;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void configureTokens() {
        when(decoder.decode("admin-token")).thenReturn(token("admin-token", "admin"));
        when(decoder.decode("user-token")).thenReturn(token("user-token", "user"));
    }

    @AfterEach
    void cleanUp() {
        orders.deleteAllById(createdOrders);
    }

    @Test
    void requiresAnAdminForAllOrderOperations() throws Exception {
        mvc.perform(get(ENDPOINT)).andExpect(status().isUnauthorized());
        mvc.perform(get(ENDPOINT).header(AUTHORIZATION, "Bearer user-token")).andExpect(status().isForbidden());
        mvc.perform(get(ENDPOINT + "/1").header(AUTHORIZATION, "Bearer user-token")).andExpect(status().isForbidden());
        mvc.perform(changeStatus(1L, "CONFIRMED").header(AUTHORIZATION, "Bearer user-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsOrdersWithDefaultsAndPaginatesInReverseChronologicalOrder() throws Exception {
        Long older = createOrder(PENDING_WHATSAPP, TEST_TIME.minusMinutes(1));
        Long recent = createOrder(CONFIRMED, TEST_TIME);
        Long highestIdAtSameTime = createOrder(PENDING_WHATSAPP, TEST_TIME);

        mvc.perform(asAdmin(get(ENDPOINT)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].id").value(highestIdAtSameTime))
                .andExpect(jsonPath("$.content[1].id").value(recent))
                .andExpect(jsonPath("$.content[2].id").value(older));

        mvc.perform(asAdmin(get(ENDPOINT).param("page", "1").param("size", "1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(recent));
    }

    @Test
    void filtersByStatusAndInclusiveUtcDates() throws Exception {
        createOrder(PENDING_WHATSAPP, LocalDateTime.parse("2025-01-14T23:59:59.999999"));
        Long start = createOrder(PENDING_WHATSAPP, LocalDateTime.parse("2025-01-15T00:00:00"));
        Long end = createOrder(CONFIRMED, LocalDateTime.parse("2025-01-16T23:59:59.999999"));
        createOrder(PENDING_WHATSAPP, LocalDateTime.parse("2025-01-17T00:00:00"));

        mvc.perform(asAdmin(get(ENDPOINT).param("status", "PENDING_WHATSAPP")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_WHATSAPP"))
                .andExpect(jsonPath("$.content[1].status").value("PENDING_WHATSAPP"))
                .andExpect(jsonPath("$.content[2].status").value("PENDING_WHATSAPP"));

        mvc.perform(asAdmin(get(ENDPOINT).param("dateFrom", "2025-01-15").param("dateTo", "2025-01-16")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(end))
                .andExpect(jsonPath("$.content[1].id").value(start));

        mvc.perform(asAdmin(get(ENDPOINT).param("dateFrom", "2025-01-15").param("dateTo", "2025-01-16")
                        .param("status", "PENDING_WHATSAPP")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(start));
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "size,0", "size,101", "dateFrom,2025-02-30", "dateTo,2025-01-16+01:00", "status,UNKNOWN"})
    void rejectsInvalidQueryParameters(String name, String value) throws Exception {
        mvc.perform(asAdmin(get(ENDPOINT).param(name, value)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void rejectsDatesInReverseOrder() throws Exception {
        mvc.perform(asAdmin(get(ENDPOINT).param("dateFrom", "2025-01-16").param("dateTo", "2025-01-15")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void returnsAnOrderWithGuestAndItemDetails() throws Exception {
        Long id = createOrder(PENDING_WHATSAPP, TEST_TIME);
        mvc.perform(asAdmin(get(ENDPOINT + "/" + id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.guestName").value("Jean Dupont"))
                .andExpect(jsonPath("$.guestPhone").value(PHONE))
                .andExpect(jsonPath("$.tableNumber").value("T5"))
                .andExpect(jsonPath("$.createdAt").value("2025-01-15T10:30:00Z"))
                .andExpect(jsonPath("$.totalAmount").value(50000.0))
                .andExpect(jsonPath("$.items[0].menuItemId").value(7))
                .andExpect(jsonPath("$.items[0].itemName").value("Produit A"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(25000.0));
    }

    @Test
    void marksAnOrderReadyAndUpdatesTheTimestamp() throws Exception {
        Long id = createOrder(PREPARING, TEST_TIME);
        mvc.perform(asAdmin(changeStatus(id, "READY"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
        var saved = orders.findById(id).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(READY);
        assertThat(saved.getUpdatedAt()).isAfter(TEST_TIME);
    }

    @Test
    void rejectsInvalidTransitionsAndPreservesTheCurrentStatus() throws Exception {
        Long ready = createOrder(READY, TEST_TIME);
        Long served = createOrder(SERVED, TEST_TIME);
        mvc.perform(asAdmin(changeStatus(ready, "PENDING_WHATSAPP"))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Transition de READY vers PENDING_WHATSAPP non autorisée."));
        mvc.perform(asAdmin(changeStatus(served, "CANCELLED"))).andExpect(status().isUnprocessableEntity());
        assertThat(orders.findById(ready).orElseThrow().getStatus()).isEqualTo(READY);
        assertThat(orders.findById(served).orElseThrow().getStatus()).isEqualTo(SERVED);
    }

    @Test
    void returnsNotFoundForAnUnknownOrder() throws Exception {
        mvc.perform(asAdmin(get(ENDPOINT + "/" + Long.MAX_VALUE))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        mvc.perform(asAdmin(changeStatus(Long.MAX_VALUE, "CONFIRMED"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void rejectsAPatchWithoutAStatus() throws Exception {
        mvc.perform(asAdmin(patch(ENDPOINT + "/1/status").contentType("application/json").content("{}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private Long createOrder(RestaurantOrderStatus status, LocalDateTime timestamp) {
        var order = new RestaurantOrder("TEST-" + UUID.randomUUID().toString().substring(0, 24), null,
                "Jean Dupont", PHONE, "T5", new BigDecimal("50000.00"));
        order.setStatus(status);
        order.addItem(7L, "Produit A", 2, new BigDecimal("25000.00"));
        Long id = orders.saveAndFlush(order).getId();
        createdOrders.add(id);
        jdbc.update("UPDATE restaurant_order SET created_at = ?, updated_at = ? WHERE id = ?", timestamp, timestamp, id);
        return id;
    }

    private static Jwt token(String token, String role) {
        return Jwt.withTokenValue(token).header("alg", "ES256").subject("807717a4-df35-483e-b9d1-90017bb040ca")
                .claim("app_metadata", Map.of("role", role)).build();
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer admin-token");
    }

    private static MockHttpServletRequestBuilder changeStatus(Long id, String status) {
        return patch(ENDPOINT + "/" + id + "/status").contentType("application/json")
                .content("{\"status\":\"" + status + "\"}");
    }
}
