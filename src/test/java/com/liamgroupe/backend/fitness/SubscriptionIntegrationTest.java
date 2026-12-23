package com.liamgroupe.backend.fitness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.liamgroupe.backend.fitness.entity.SubscriptionPlan;
import com.liamgroupe.backend.fitness.entity.SubscriptionStatus;
import com.liamgroupe.backend.fitness.entity.UserSubscription;
import com.liamgroupe.backend.fitness.repository.SubscriptionPlanRepository;
import com.liamgroupe.backend.fitness.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static com.liamgroupe.backend.fitness.entity.SubscriptionStatus.ACTIVE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@AutoConfigureMockMvc
class SubscriptionIntegrationTest {

    private static final String ENDPOINT = "/api/fitness/subscriptions";
    private static final String ACTIVE_CONFLICT = "Un abonnement actif existe déjà. Annulez-le ou attendez son expiration.";
    private final UUID userId = UUID.randomUUID();
    private final UUID otherUser = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private SubscriptionPlanRepository plans;
    @Autowired
    private UserSubscriptionRepository subscriptions;
    @MockBean
    private JwtDecoder decoder;

    private SubscriptionPlan plan;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @BeforeEach
    void preparePlanAndJwt() {
        plan = plans.saveAndFlush(new SubscriptionPlan("Mensuel", null, 30, new BigDecimal("25000.00")));
        when(decoder.decode("fitness-user")).thenReturn(Jwt.withTokenValue("fitness-user")
                .header("alg", "ES256").subject(userId.toString()).build());
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM user_subscription WHERE user_id IN (?, ?)", userId, otherUser);
        if (plan != null) {
            plans.deleteById(plan.getId());
        }
    }

    @Test
    void requiresAuthentication() throws Exception {
        mvc.perform(request(plan.getId())).andExpect(status().isUnauthorized());
        assertThat(subscriptions.findByUserIdAndStatus(userId, ACTIVE)).isEmpty();
    }

    @Test
    void createsTheSubscriptionForTheJwtSubjectAndRejectsASecondOne() throws Exception {
        var response = mvc.perform(authenticated(post(ENDPOINT).contentType("application/json").content("""
                {"planId":%d,"userId":"%s","planPrice":1}
                """.formatted(plan.getId(), otherUser))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planId").value(plan.getId()))
                .andExpect(jsonPath("$.planName").value("Mensuel"))
                .andExpect(jsonPath("$.planPrice").value(25000.0))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.userId").doesNotHaveJsonPath())
                .andReturn().getResponse();
        var body = json.readTree(response.getContentAsByteArray());
        assertThat(LocalDate.parse(body.get("endDate").asText()))
                .isEqualTo(LocalDate.parse(body.get("startDate").asText()).plusDays(30));
        var saved = subscriptions.findById(body.get("id").asLong()).orElseThrow();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(subscriptions.findByUserIdAndStatus(otherUser, ACTIVE)).isEmpty();

        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value(ACTIVE_CONFLICT));
    }

    @Test
    void rejectsUnknownAndInactivePlans() throws Exception {
        mvc.perform(authenticated(request(Long.MAX_VALUE))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
        plan.setActive(false);
        plans.saveAndFlush(plan);
        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @ParameterizedTest
    @EnumSource(value = SubscriptionStatus.class, names = {"EXPIRED", "CANCELLED"})
    void allowsASeparateSubscriptionAfterAFormerOne(SubscriptionStatus formerStatus) throws Exception {
        var previous = new UserSubscription(userId, plan, LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 14));
        previous.setStatus(formerStatus);
        subscriptions.saveAndFlush(previous);

        mvc.perform(authenticated(request(plan.getId()))).andExpect(status().isCreated());

        var active = subscriptions.findByUserIdAndStatus(userId, ACTIVE).orElseThrow();
        assertThat(active.getId()).isNotEqualTo(previous.getId());
        assertThat(subscriptions.findById(previous.getId()).orElseThrow().getStatus()).isEqualTo(formerStatus);
    }

    @Test
    void allowsOnlyOneOfTwoConcurrentRequestsForTheSameUser() throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Integer> subscribe = () -> {
            ready.countDown();
            assertThat(start.await(10, SECONDS)).isTrue();
            return mvc.perform(authenticated(request(plan.getId()))).andReturn().getResponse().getStatus();
        };

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(subscribe);
            var second = executor.submit(subscribe);
            try {
                assertThat(ready.await(10, SECONDS)).isTrue();
            } finally {
                start.countDown();
            }
            assertThat(List.of(first.get(20, SECONDS), second.get(20, SECONDS))).containsExactlyInAnyOrder(201, 409);
        }

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_subscription WHERE user_id = ? AND status = 'ACTIVE'",
                Long.class, userId)).isEqualTo(1L);
    }

    private static MockHttpServletRequestBuilder request(Long planId) {
        return post(ENDPOINT).contentType("application/json").content("{\"planId\":" + planId + "}");
    }

    private static MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header(AUTHORIZATION, "Bearer fitness-user");
    }
}
