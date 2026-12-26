package com.liamgroupe.backend.restaurant;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liamgroupe.backend.restaurant.entity.MenuItemCategory;
import com.liamgroupe.backend.restaurant.entity.RestaurantMenuItem;
import com.liamgroupe.backend.restaurant.entity.RestaurantOrder;
import com.liamgroupe.backend.restaurant.repository.RestaurantMenuItemRepository;
import com.liamgroupe.backend.restaurant.repository.RestaurantOrderRepository;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key",
        "liam.whatsapp.restaurant.number=+236 76 00 00 00",
        "liam.whatsapp.shop.number=+236 70 00 00 00"
})
@AutoConfigureMockMvc
class RestaurantGuestOrderIntegrationTest {

    private static final String ENDPOINT = "/api/restaurant/orders/guest";
    private final String guestName = "Recette OGAB " + UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RestaurantMenuItemRepository menu;
    @Autowired
    private RestaurantOrderRepository orders;
    @MockBean
    private OrderNumberGenerator numbers;

    private List<Long> menuIds = List.of();

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void setUp() {
        var generator = new OrderNumberGenerator();
        when(numbers.generate("OGAB")).thenAnswer(call -> generator.generate("OGAB"));
        menuIds = menu.saveAllAndFlush(List.of(
                new RestaurantMenuItem("Poulet braisé", null, MenuItemCategory.PLAT, new BigDecimal("8000.00"), null),
                new RestaurantMenuItem("Boisson locale", null, MenuItemCategory.BOISSON, new BigDecimal("5000.00"), null)))
                .stream().map(RestaurantMenuItem::getId).toList();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM restaurant_order WHERE guest_name = ?", guestName);
        menu.deleteAllById(menuIds);
    }

    @Test
    void createsAnAnonymousOrderUsingRestaurantPricesAndTheRestaurantNumber() throws Exception {
        var response = send("""
                {"items":[{"menuItemId":%d,"quantity":1,"unitPrice":1},{"menuItemId":%d,"quantity":2}],
                 "guestName":"%s","guestPhone":"+236 75 00 00 00","tableNumber":" T5 ",
                 "orderNo":"OGAB-20000101-0000","totalAmount":1,"userId":"%s"}
                """.formatted(menuIds.getFirst(), menuIds.getLast(), guestName, UUID.randomUUID()))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var body = json.readTree(response.getContentAsByteArray());
        String orderNo = body.get("orderNo").asText();
        assertThat(orderNo).matches("OGAB-[0-9]{8}-[0-9]{4}").isNotEqualTo("OGAB-20000101-0000");
        assertThat(response.getHeader("Location")).isEqualTo("/api/restaurant/orders/" + orderNo);
        assertThat(body.get("totalAmount").decimalValue()).isEqualByComparingTo("18000.00");
        var link = URI.create(body.get("whatsappUrl").asText());
        assertThat(link.getHost()).isEqualTo("wa.me");
        assertThat(link.getPath()).isEqualTo("/23676000000").isNotEqualTo("/23670000000");
        assertThat(link.getQuery()).contains(orderNo, "Table : T5", "Total : 18 000 FCFA");

        var order = jdbc.queryForMap("SELECT id, user_id, table_number, status, total_amount FROM restaurant_order WHERE order_no = ?", orderNo);
        assertThat(order.get("user_id")).isNull();
        assertThat(order.get("table_number")).isEqualTo("T5");
        assertThat(order.get("status")).isEqualTo("PENDING_WHATSAPP");
        assertThat((BigDecimal) order.get("total_amount")).isEqualByComparingTo("18000.00");
        assertThat(jdbc.queryForList("SELECT unit_price FROM restaurant_order_item WHERE order_id = ? ORDER BY id",
                BigDecimal.class, order.get("id"))).containsExactly(new BigDecimal("8000.00"), new BigDecimal("5000.00"));
    }

    @Test
    void exposesOnlyPublicFieldsWithoutAuthentication() throws Exception {
        String location = send("""
                {"items":[{"menuItemId":%d,"quantity":1}],"guestName":"%s",
                 "guestPhone":"+236 75 00 00 00","tableNumber":"T5"}
                """.formatted(menuIds.getFirst(), guestName)).andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith("/api/restaurant/orders/");
        String orderNo = location.substring(location.lastIndexOf('/') + 1);
        jdbc.update("""
                UPDATE restaurant_order SET created_at = TIMESTAMP '2025-01-15 12:00:00', status = 'READY'
                WHERE order_no = ?
                """, orderNo);

        mvc.perform(get(location)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "orderNo": "%s",
                          "status": "READY",
                          "totalAmount": 8000.00,
                          "createdAt": "2025-01-15T12:00:00Z",
                          "items": [{"itemName": "Poulet braisé", "quantity": 1, "unitPrice": 8000.00}]
                        }
                        """.formatted(orderNo), true));
    }

    @Test
    void returnsNotFoundForAnUnknownOrAccountOrder() throws Exception {
        assertPublicOrderNotFound("OGAB-20000101-0000");
        String orderNo = "OGAB-20991231-0102";
        var order = orders.saveAndFlush(new RestaurantOrder(orderNo, UUID.randomUUID(), null, null, "T5", BigDecimal.ZERO));
        try {
            assertPublicOrderNotFound(orderNo);
        } finally {
            orders.deleteById(order.getId());
        }
    }

    private void assertPublicOrderNotFound(String orderNo) throws Exception {
        String path = "/api/restaurant/orders/" + orderNo;
        mvc.perform(get(path)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Commande introuvable"))
                .andExpect(jsonPath("$.path").value(path));
    }

    @Test
    void returnsApiErrorForInvalidInput() throws Exception {
        send("""
                {"items":[{"menuItemId":%d,"quantity":0}],"guestName":"%s",
                 "guestPhone":"--------","tableNumber":"Terrasse-33"}
                """.formatted(menuIds.getFirst(), guestName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.path").value(ENDPOINT))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItems("items[0].quantity", "guestPhone", "tableNumber")));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM restaurant_order WHERE guest_name = ?", Long.class, guestName))
                .isZero();
    }

    @Test
    void rejectsLineBreaksInTheSingleLineFields() throws Exception {
        send("""
                {"items":[{"menuItemId":%d,"quantity":1}],"guestName":"%s\\nKotto",
                 "guestPhone":"+236 75\\n00 00 00","tableNumber":"T5\\n"}
                """.formatted(menuIds.getFirst(), guestName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItems("guestName", "guestPhone", "tableNumber")));
    }

    @Test
    void returns404Or422WhenTheItemCannotBeOrdered() throws Exception {
        send(orderBody(-1)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        var unavailable = menu.findById(menuIds.getFirst()).orElseThrow();
        unavailable.setAvailable(false);
        menu.saveAndFlush(unavailable);
        send(orderBody(unavailable.getId())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void retriesAfterTheRestaurantUniqueConstraintRejectsAnOrderNumber() throws Exception {
        String used = "OGAB-20991231-0100";
        String next = "OGAB-20991231-0101";
        orders.saveAndFlush(new RestaurantOrder(used, null, guestName, "+236 75 00 00 00", null, BigDecimal.ZERO));
        when(numbers.generate("OGAB")).thenReturn(used, next);

        send(orderBody(menuIds.getFirst())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNo").value(next));
        assertThat(orders.findByOrderNo(next).orElseThrow().getTableNumber()).isNull();
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post(ENDPOINT).contentType("application/json").content(body));
    }

    private String orderBody(long menuItemId) {
        return """
                {"items":[{"menuItemId":%d,"quantity":1}],"guestName":"%s","guestPhone":"+236 75 00 00 00"}
                """.formatted(menuItemId, guestName);
    }
}
