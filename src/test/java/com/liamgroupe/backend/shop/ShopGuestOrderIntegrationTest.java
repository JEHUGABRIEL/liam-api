package com.liamgroupe.backend.shop;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liamgroupe.backend.shared.util.OrderNumberGenerator;
import com.liamgroupe.backend.shop.entity.ShopOrder;
import com.liamgroupe.backend.shop.entity.ShopProduct;
import com.liamgroupe.backend.shop.repository.ShopOrderRepository;
import com.liamgroupe.backend.shop.repository.ShopProductRepository;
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
        "liam.whatsapp.shop.number=+236 70 00 00 00"
})
@AutoConfigureMockMvc
class ShopGuestOrderIntegrationTest {

    private static final String ORDERS_ENDPOINT = "/api/shop/orders";
    private static final String ENDPOINT = ORDERS_ENDPOINT + "/guest";
    private final String guestName = "Recette " + UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ShopProductRepository products;
    @Autowired
    private ShopOrderRepository orders;
    @MockBean
    private OrderNumberGenerator numbers;

    private Long firstProduct;
    private Long secondProduct;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> required("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> required("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> required("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> required("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void setUp() {
        var realNumbers = new OrderNumberGenerator();
        when(numbers.generate("ORD")).thenAnswer(call -> realNumbers.generate("ORD"));
        firstProduct = products.save(new ShopProduct("Produit A", null, new BigDecimal("25000.00"), null)).getId();
        secondProduct = products.save(new ShopProduct("Produit B", null, new BigDecimal("15000.00"), null)).getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM shop_order WHERE guest_name = ?", guestName);
        if (firstProduct != null && secondProduct != null) {
            products.deleteAllById(List.of(firstProduct, secondProduct));
        } else if (firstProduct != null) {
            products.deleteById(firstProduct);
        }
    }

    @Test
    void createsAndPersistsAnAnonymousOrderUsingCatalogPrices() throws Exception {
        var response = send("""
                {"items":[{"productId":%d,"quantity":2,"unitPrice":1},{"productId":%d,"quantity":1}],
                 "guestName":"%s","guestPhone":"+236 72 00 00 00","totalAmount":1,"userId":"%s"}
                """.formatted(firstProduct, secondProduct, guestName, UUID.randomUUID()))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var body = json.readTree(response.getContentAsByteArray());
        String number = body.get("orderNo").asText();
        assertThat(number).matches("ORD-[0-9]{8}-[0-9]{4}");
        assertThat(response.getHeader("Location")).isEqualTo("/api/shop/orders/" + number);
        assertThat(body.get("totalAmount").decimalValue()).isEqualByComparingTo("65000.00");
        assertThat(URI.create(body.get("whatsappUrl").asText()).getQuery()).contains(number, "Total : 65 000 FCFA");

        var order = jdbc.queryForMap("SELECT id, user_id, whatsapp_sent_at, status, total_amount FROM shop_order WHERE order_no = ?", number);
        assertThat(order.get("user_id")).isNull();
        assertThat(order.get("whatsapp_sent_at")).isNull();
        assertThat(order.get("status")).isEqualTo("PENDING_WHATSAPP");
        assertThat((BigDecimal) order.get("total_amount")).isEqualByComparingTo("65000.00");
        assertThat(jdbc.queryForList("SELECT unit_price FROM shop_order_item WHERE order_id = ? ORDER BY id",
                BigDecimal.class, order.get("id"))).containsExactly(new BigDecimal("25000.00"), new BigDecimal("15000.00"));
    }

    @Test
    void returnsOnlyThePublicFieldsForAGuestOrderWithoutAuthentication() throws Exception {
        String location = send(orderBody(firstProduct)).andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith(ORDERS_ENDPOINT + "/");
        String orderNo = location.substring(ORDERS_ENDPOINT.length() + 1);
        jdbc.update("""
                UPDATE shop_order SET created_at = TIMESTAMP '2025-01-15 10:30:00',
                    whatsapp_sent_at = TIMESTAMP '2025-01-15 11:00:00', status = 'CONFIRMED'
                WHERE order_no = ?
                """, orderNo);

        mvc.perform(get(location)).andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "orderNo": "%s",
                          "status": "CONFIRMED",
                          "totalAmount": 25000.00,
                          "createdAt": "2025-01-15T10:30:00Z",
                          "items": [{"productName": "Produit A", "quantity": 1, "unitPrice": 25000.00}]
                        }
                        """.formatted(orderNo), true));
    }

    @Test
    void returnsApiErrorForAnUnknownOrderNumber() throws Exception {
        expectOrderNotFound("ORD-20000101-0000");
    }

    @Test
    void returnsTheSameApiErrorForAnOrderLinkedToAnAccount() throws Exception {
        String orderNo = "ORD-20991231-0102";
        var order = orders.saveAndFlush(new ShopOrder(orderNo, UUID.randomUUID(), null, null, BigDecimal.ZERO));
        try {
            expectOrderNotFound(orderNo);
        } finally {
            orders.deleteById(order.getId());
        }
    }

    private void expectOrderNotFound(String orderNo) throws Exception {
        String path = ORDERS_ENDPOINT + "/" + orderNo;
        mvc.perform(get(path)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.timestamp").isString())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Commande introuvable"))
                .andExpect(jsonPath("$.path").value(path));
    }

    @Test
    void returnsApiErrorWithFieldsForAnInvalidRequest() throws Exception {
        send("""
                {"items":[{"productId":%d,"quantity":0}],"guestName":"%s","guestPhone":"--------"}
                """.formatted(firstProduct, guestName))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.path").value(ENDPOINT))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItems("items[0].quantity", "guestPhone")));
        assertThat(orderCount()).isZero();
    }

    @Test
    void returns404Or422WhenACatalogProductCannotBeOrdered() throws Exception {
        send(orderBody(-1)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        var inactive = products.findById(firstProduct).orElseThrow();
        inactive.setActive(false);
        products.save(inactive);
        send(orderBody(firstProduct)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
        assertThat(orderCount()).isZero();
    }

    @Test
    void retriesAfterPostgresRejectsAnAlreadyUsedOrderNumber() throws Exception {
        String used = "ORD-20991231-0100";
        String unused = "ORD-20991231-0101";
        orders.saveAndFlush(new ShopOrder(used, null, guestName, "+236 72 00 00 00", BigDecimal.ZERO));
        when(numbers.generate("ORD")).thenReturn(used, unused);

        send(orderBody(firstProduct)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNo").value(unused));
        assertThat(orderCount()).isEqualTo(2);
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post(ENDPOINT).contentType("application/json").content(body));
    }

    private String orderBody(long productId) {
        return """
                {"items":[{"productId":%d,"quantity":1}],"guestName":"%s","guestPhone":"+236 72 00 00 00"}
                """.formatted(productId, guestName);
    }

    private Long orderCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM shop_order WHERE guest_name = ?", Long.class, guestName);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Variable de test requise : " + name);
        }
        return value;
    }
}
